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
 * <p>Each API call opens a fresh connection (herdr closes connections after responding).
 * Unix domain sockets are cheap; this keeps things simple.
 */
public final class Herdr implements AutoCloseable {
    private final Path socketPath;
    private final HerdrApi api;
    private final ResponseResult.PongResult server;
    private volatile boolean closed;

    public static Herdr connect() { return connect(SocketLocator.locate()); }

    public static Herdr connect(Path socketPath) {
        // ponytail: one throwaway connection just for the ping — herdr closes it after responding
        ResponseResult.PongResult pong;
        try (var conn = HerdrConnection.open(socketPath)) {
            var tempApi = new HerdrApi(conn::call);
            pong = tempApi.server().ping(new PingParams());
        }
        if (pong.protocol() < HerdrProtocol.PROTOCOL)
            throw new HerdrProtocolException("herdr server speaks protocol " + pong.protocol()
                    + " but this jherdr was generated for protocol " + HerdrProtocol.PROTOCOL
                    + " — upgrade herdr or use a matching jherdr version");
        return new Herdr(socketPath, pong);
    }

    private Herdr(Path socketPath, ResponseResult.PongResult server) {
        this.socketPath = socketPath;
        this.server = server;
        this.api = new HerdrApi(this::call);
    }

    /** Opens a fresh connection, sends one call, returns the result. */
    private JsonNode call(String method, JsonNode params) {
        if (closed) throw new HerdrTransportException("Herdr instance is closed");
        try (var conn = HerdrConnection.open(socketPath)) {
            return conn.call(method, params);
        }
    }

    public HerdrApi api() { return api; }
    public Path socketPath() { return socketPath; }
    public String serverVersion() { return server.version(); }
    public long serverProtocol() { return server.protocol(); }
    public JsonNode raw(String method, JsonNode params) { return call(method, params); }

    public Events events() { return new Events(this); }
    public WorkspaceRef workspace(String label) { return new WorkspaceRef(this, label); }
    public PaneRef currentPane() { return PaneRef.current(this); }

    @Override public void close() { closed = true; }
}
