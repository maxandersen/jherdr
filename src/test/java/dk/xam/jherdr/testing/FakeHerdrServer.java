package dk.xam.jherdr.testing;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.*;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.channels.Channels;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * In-process NDJSON server on a temp unix socket. Script responses per method with
 * {@link #onMethod}; handlers can also push extra lines (subscription events) via the client link.
 * Published in the jherdr test-jar so downstream tools can test without a real herdr.
 */
public final class FakeHerdrServer implements AutoCloseable {
    public interface ClientLink { void sendLine(String line); }
    public interface Handler { void handle(String id, JsonNode params, ClientLink client); }

    private static final ObjectMapper JSON = new ObjectMapper();
    private final Path socketPath;
    private final ServerSocketChannel server;
    private final Map<String, Handler> handlers = new ConcurrentHashMap<>();
    private final List<JsonNode> received = new CopyOnWriteArrayList<>();
    // Tracks accepted client channels so close() can sever them: closing only the listening
    // ServerSocketChannel does not disconnect already-accepted SocketChannels (verified experimentally).
    private final Set<SocketChannel> clients = ConcurrentHashMap.newKeySet();
    private volatile boolean closed;

    public static FakeHerdrServer start() throws IOException {
        Path dir = Files.createTempDirectory("jherdr-fake");
        Path sock = dir.resolve("fake.sock");
        var server = ServerSocketChannel.open(StandardProtocolFamily.UNIX);
        server.bind(UnixDomainSocketAddress.of(sock));
        var fake = new FakeHerdrServer(sock, server);
        Thread.startVirtualThread(fake::acceptLoop);
        return fake;
    }

    private FakeHerdrServer(Path socketPath, ServerSocketChannel server) {
        this.socketPath = socketPath;
        this.server = server;
    }

    public Path socketPath() { return socketPath; }

    /** Snapshot of all requests seen so far; ordering is best-effort aggregate across clients. */
    public List<JsonNode> receivedRequests() { return List.copyOf(received); }
    public FakeHerdrServer onMethod(String method, Handler handler) {
        handlers.put(method, handler);
        return this;
    }

    /** Convenience: respond to a method with a fixed result JSON (object source). */
    public FakeHerdrServer respond(String method, String resultJson) {
        return onMethod(method, (id, params, client) ->
                client.sendLine("{\"id\":\"" + id + "\",\"result\":" + resultJson + "}"));
    }

    private void acceptLoop() {
        while (!closed) {
            try {
                SocketChannel ch = server.accept();
                clients.add(ch);
                Thread.startVirtualThread(() -> serve(ch));
            } catch (IOException e) {
                return; // closed
            }
        }
    }

    private void serve(SocketChannel ch) {
        try (ch;
             var in = new BufferedReader(Channels.newReader(ch, StandardCharsets.UTF_8));
             var rawOut = new BufferedWriter(Channels.newWriter(ch, StandardCharsets.UTF_8))) {
            ClientLink link = line -> {
                synchronized (rawOut) {
                    try {
                        rawOut.write(line);
                        rawOut.write('\n');
                        rawOut.flush();
                    } catch (IOException e) {
                        throw new UncheckedIOException(e);
                    }
                }
            };
            String line;
            while ((line = in.readLine()) != null) {
                JsonNode req = JSON.readTree(line);
                received.add(req);
                String id = req.path("id").asText();
                String method = req.path("method").asText();
                Handler h = handlers.get(method);
                if (h != null) h.handle(id, req.path("params"), link);
                else link.sendLine("{\"id\":\"" + id
                        + "\",\"error\":{\"code\":\"not_found\",\"message\":\"unknown method " + method + "\"}}");
            }
        } catch (IOException | UncheckedIOException ignored) {
            // client went away — fine for a test fixture
        } finally {
            clients.remove(ch);
        }
    }

    /** Stops accepting, severs all accepted client connections, and removes the temp socket dir. */
    @Override
    public void close() throws IOException {
        closed = true;
        server.close();
        for (SocketChannel ch : clients) {
            try { ch.close(); } catch (IOException ignored) { }
        }
        Files.deleteIfExists(socketPath);
        Files.deleteIfExists(socketPath.getParent());
    }
}
