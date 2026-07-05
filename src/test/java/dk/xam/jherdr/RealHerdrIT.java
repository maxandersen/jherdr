package dk.xam.jherdr;

import dk.xam.jherdr.api.HerdrProtocol;
import dk.xam.jherdr.api.params.PingParams;
import dk.xam.jherdr.protocol.SocketLocator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import static org.junit.jupiter.api.Assertions.*;

/** Read-only smoke test against a live herdr. Auto-skips when no socket exists. */
@EnabledIf("herdrAvailable")
class RealHerdrIT {
    static boolean herdrAvailable() {
        try { return java.nio.file.Files.exists(SocketLocator.locate()); }
        catch (Exception e) { return false; }
    }

    @Test
    void pingAndListAgainstRealServer() throws Exception {
        try (var herdr = Herdr.connect()) {
            assertTrue(herdr.serverProtocol() >= HerdrProtocol.PROTOCOL);
            var workspaces = herdr.api().workspace().list(new dk.xam.jherdr.api.params.EmptyParams()).workspaces();
            assertNotNull(workspaces);
            assertFalse(workspaces.isEmpty(), "expected at least one workspace on a running herdr");
        }
    }

    @Test
    void subscribeAckRoundTrip() throws Exception {
        try (var herdr = Herdr.connect();
             var sub = herdr.events().subscribe(EventFilter.workspaces())) {
            assertNotNull(sub);
        }
    }
}
