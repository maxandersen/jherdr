package dk.xam.jherdr.protocol;

import java.nio.file.Path;
import java.util.Map;

/**
 * Resolves the herdr socket endpoint like the herdr CLI does:
 * explicit path → HERDR_SOCKET_PATH → HERDR_SESSION → default.
 * Default verified via `herdr status` (0.7.1-preview): ~/.config/herdr/herdr.sock
 * ASSUMPTION (integration-verified only): session "name" maps to herdr.name.sock in the config dir.
 * On Windows: named pipe at \\.\pipe\herdr (or herdr.session).
 */
public final class SocketLocator {
    static final boolean WINDOWS = System.getProperty("os.name", "").startsWith("Windows");

    public static Path locate(Path explicit, Map<String, String> env) {
        if (explicit != null) return explicit;
        String p = env.get("HERDR_SOCKET_PATH");
        if (p != null && !p.isBlank()) return Path.of(p);
        String session = env.get("HERDR_SESSION");
        if (WINDOWS) return pipePath(session);
        if (session != null && !session.isBlank()) return herdrDir(env).resolve("herdr." + session + ".sock");
        return herdrDir(env).resolve("herdr.sock");
    }

    public static Path locate() { return locate(null, System.getenv()); }

    /** Windows named pipe: \\.\pipe\herdr or \\.\pipe\herdr.session */
    private static Path pipePath(String session) {
        String name = (session != null && !session.isBlank()) ? "herdr." + session : "herdr";
        return Path.of("\\\\.\\pipe\\" + name);
    }

    private static Path herdrDir(Map<String, String> env) {
        String xdg = env.get("XDG_CONFIG_HOME");
        Path config = (xdg != null && !xdg.isBlank())
                ? Path.of(xdg)
                : Path.of(env.getOrDefault("HOME", System.getProperty("user.home"))).resolve(".config");
        return config.resolve("herdr");
    }

    private SocketLocator() {}
}
