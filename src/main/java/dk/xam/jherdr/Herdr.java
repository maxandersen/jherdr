package dk.xam.jherdr;

import com.fasterxml.jackson.databind.JsonNode;
import dk.xam.jherdr.api.HerdrApi;
import dk.xam.jherdr.api.HerdrProtocol;
import dk.xam.jherdr.api.params.PingParams;
import dk.xam.jherdr.api.results.ResponseResult;
import dk.xam.jherdr.protocol.*;
import java.nio.file.Path;

/**
 * Entry point: locate socket, connect, ping, verify protocol.
 *
 * <p>Thread-safe: a {@code Herdr} (and its {@link #connection()}) is safe to share across
 * threads — every call is id-correlated over the one connection.
 */
public final class Herdr implements AutoCloseable {
    private final Path socketPath;
    private final HerdrConnection connection;
    private final HerdrApi api;
    private final ResponseResult.PongResult server;

    public static Herdr connect() { return connect(SocketLocator.locate()); }

    public static Herdr connect(Path socketPath) {
        var conn = HerdrConnection.open(socketPath);
        try {
            var api = new HerdrApi(conn::call);
            var pong = api.server().ping(new PingParams());
            // Generated bindings match HerdrProtocol.PROTOCOL; an older server may lack
            // methods/fields we generated against. Newer is fine (unknown-tolerant).
            if (pong.protocol() < HerdrProtocol.PROTOCOL)
                throw new HerdrProtocolException("herdr server speaks protocol " + pong.protocol()
                        + " but this jherdr was generated for protocol " + HerdrProtocol.PROTOCOL
                        + " — upgrade herdr or use a matching jherdr version");
            return new Herdr(socketPath, conn, api, pong);
        } catch (RuntimeException e) {
            conn.close();
            throw e;
        }
    }

    private Herdr(Path socketPath, HerdrConnection connection, HerdrApi api, ResponseResult.PongResult server) {
        this.socketPath = socketPath;
        this.connection = connection;
        this.api = api;
        this.server = server;
    }

    public HerdrApi api() { return api; }
    public HerdrConnection connection() { return connection; }
    public Path socketPath() { return socketPath; }
    public String serverVersion() { return server.version(); }
    public long serverProtocol() { return server.protocol(); }
    /**
     * Sends a raw method call. {@code params} must already be a {@link JsonNode};
     * to build one from a typed params object use {@code api().raw(...)}.
     */
    public JsonNode raw(String method, JsonNode params) { return connection.call(method, params); }

    // public Events events() { return new Events(this); }                    // Task 14
    public WorkspaceRef workspace(String label) { return new WorkspaceRef(this, label); }
    public PaneRef currentPane() { return PaneRef.current(this); }

    @Override public void close() { connection.close(); }
}
