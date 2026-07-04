package dk.xam.jherdr.protocol;

import dk.xam.jherdr.testing.FakeHerdrServer;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class UnixSocketTransportTest {
    @Test
    void roundTripsLines() throws Exception {
        try (var server = FakeHerdrServer.start()) {
            server.respond("ping", "{\"type\":\"pong\",\"version\":\"t\",\"protocol\":15}");
            try (HerdrTransport t = UnixSocketTransport.connect(server.socketPath())) {
                t.writeLine("{\"id\":\"req_1\",\"method\":\"ping\",\"params\":{}}");
                String reply = t.readLine();
                assertTrue(reply.contains("\"pong\""));
            }
        }
    }

    @Test
    void connectToMissingSocketThrowsTransportException() {
        assertThrows(HerdrTransportException.class,
                () -> UnixSocketTransport.connect(java.nio.file.Path.of("/nonexistent/herdr.sock")));
    }
}
