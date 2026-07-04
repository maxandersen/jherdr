package dk.xam.jherdr.protocol;

import org.junit.jupiter.api.Test;
import java.nio.file.Path;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class SocketLocatorTest {
    @Test void explicitPathWins() {
        assertEquals(Path.of("/tmp/x.sock"),
                SocketLocator.locate(Path.of("/tmp/x.sock"), Map.of("HERDR_SOCKET_PATH", "/other")));
    }
    @Test void envSocketPathSecond() {
        assertEquals(Path.of("/tmp/env.sock"),
                SocketLocator.locate(null, Map.of("HERDR_SOCKET_PATH", "/tmp/env.sock", "HERDR_SESSION", "s")));
    }
    @Test void sessionNameThird() {
        assertEquals(Path.of("/home/u/.config/herdr/herdr.dev.sock"),
                SocketLocator.locate(null, Map.of("HERDR_SESSION", "dev", "HOME", "/home/u")));
    }
    @Test void defaultLast() {
        assertEquals(Path.of("/home/u/.config/herdr/herdr.sock"),
                SocketLocator.locate(null, Map.of("HOME", "/home/u")));
    }
    @Test void xdgConfigHomeRespected() {
        assertEquals(Path.of("/xdg/herdr/herdr.sock"),
                SocketLocator.locate(null, Map.of("XDG_CONFIG_HOME", "/xdg", "HOME", "/home/u")));
    }
}
