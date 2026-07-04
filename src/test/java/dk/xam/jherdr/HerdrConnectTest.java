package dk.xam.jherdr;

import dk.xam.jherdr.testing.FakeHerdrServer;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class HerdrConnectTest {
    @Test
    void connectPingsAndExposesServerInfo() throws Exception {
        try (var server = FakeHerdrServer.start()) {
            server.respond("ping", "{\"type\":\"pong\",\"version\":\"0.7.1-test\",\"protocol\":15}");
            try (var herdr = Herdr.connect(server.socketPath())) {
                assertEquals("0.7.1-test", herdr.serverVersion());
                assertEquals(15, herdr.serverProtocol());
                assertNotNull(herdr.api());
                assertNotNull(herdr.raw("ping", null));
            }
        }
    }

    @Test
    void olderServerProtocolIsRejectedWithClearMessage() throws Exception {
        try (var server = FakeHerdrServer.start()) {
            server.respond("ping", "{\"type\":\"pong\",\"version\":\"0.1\",\"protocol\":1}");
            var e = assertThrows(dk.xam.jherdr.protocol.HerdrProtocolException.class,
                    () -> Herdr.connect(server.socketPath()));
            assertTrue(e.getMessage().contains("protocol 1"));
        }
    }
}
