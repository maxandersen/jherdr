package dk.xam.jherdr.protocol;

import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;

/**
 * One socket to herdr: blocking request/response correlated by id, plus routing of
 * pushed subscription-event lines. A single virtual thread owns all reads.
 */
public final class HerdrConnection implements AutoCloseable {
    private final HerdrTransport transport;
    private final Map<String, CompletableFuture<Envelope.Incoming>> pending = new ConcurrentHashMap<>();
    private final Map<String, BlockingQueue<JsonNode>> subscriptionSinks = new ConcurrentHashMap<>();
    private final AtomicLong ids = new AtomicLong();
    private final Duration defaultTimeout;
    private volatile boolean closed;
    private volatile HerdrException closeCause;

    public static HerdrConnection open(Path socketPath) {
        HerdrTransport transport = SocketLocator.WINDOWS
                ? NamedPipeTransport.connect(socketPath)
                : UnixSocketTransport.connect(socketPath);
        return new HerdrConnection(transport, Duration.ofSeconds(30));
    }

    public HerdrConnection(HerdrTransport transport, Duration defaultTimeout) {
        this.transport = transport;
        this.defaultTimeout = defaultTimeout;
        Thread.startVirtualThread(this::readLoop);
    }

    public JsonNode call(String method, JsonNode params) { return call(method, params, defaultTimeout); }

    public JsonNode call(String method, JsonNode params, Duration timeout) {
        var in = exchange(method, params, timeout);
        if (in.kind() == Envelope.Kind.ERROR) throw new HerdrErrorException(in.errorCode(), in.errorMessage());
        if (in.kind() != Envelope.Kind.RESULT)
            throw new HerdrProtocolException("expected result for " + method + ", got " + in.kind());
        return in.result();
    }

    /**
     * Sends a request whose connection stays subscribed after the ack: subsequent lines
     * carrying this id are delivered to the returned queue. Caller owns polling it.
     *
     * <p>Ownership contract: the returned queue is unbounded and the caller must keep
     * draining it, or events accumulate for the life of the connection. There is no
     * per-subscription unsubscribe at this layer — the sink lives until the connection
     * is closed. The ack is an ordinary RESULT/ERROR envelope; pushed events may already
     * be queuing concurrently by the time this method returns.
     */
    public BlockingQueue<JsonNode> subscribe(String method, JsonNode params, Duration ackTimeout) {
        var queue = new LinkedBlockingQueue<JsonNode>();
        String id = nextId();
        subscriptionSinks.put(id, queue);
        try {
            var in = sendAndAwait(id, method, params, ackTimeout);
            if (in.kind() == Envelope.Kind.ERROR) {
                subscriptionSinks.remove(id);
                throw new HerdrErrorException(in.errorCode(), in.errorMessage());
            }
            return queue;
        } catch (RuntimeException e) {
            subscriptionSinks.remove(id);
            throw e;
        }
    }

    private Envelope.Incoming exchange(String method, JsonNode params, Duration timeout) {
        return sendAndAwait(nextId(), method, params, timeout);
    }

    private Envelope.Incoming sendAndAwait(String id, String method, JsonNode params, Duration timeout) {
        if (closed) throw closedFor(method);
        var future = new CompletableFuture<Envelope.Incoming>();
        pending.put(id, future);
        // Re-check after publishing the future: close() may have drained pending
        // between the early check and the put, which would strand this future.
        if (closed) {
            pending.remove(id);
            throw closedFor(method);
        }
        try {
            transport.writeLine(Envelope.encodeRequest(id, method, params));
            return future.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (IOException e) {
            throw new HerdrTransportException("write failed for " + method, e);
        } catch (TimeoutException e) {
            throw new HerdrTimeoutException(method + " timed out after " + timeout);
        } catch (ExecutionException e) {
            if (e.getCause() instanceof RuntimeException re) throw re;
            throw new HerdrTransportException("call failed: " + method, e.getCause());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new HerdrTransportException("interrupted waiting for " + method, e);
        } finally {
            pending.remove(id);
        }
    }

    private String nextId() { return "req_" + ids.incrementAndGet(); }

    private void readLoop() {
        try {
            String line;
            while ((line = transport.readLine()) != null) {
                Envelope.Incoming in = Envelope.decode(line);
                if (in.kind() == Envelope.Kind.EVENT) {
                    var sink = in.id() == null ? null : subscriptionSinks.get(in.id());
                    if (sink != null) sink.add(in.event());
                    // unknown event ids are dropped by design: never crash on unrecognized pushes
                } else {
                    var future = in.id() == null ? null : pending.remove(in.id());
                    if (future != null) future.complete(in);
                }
            }
            failAll(new HerdrTransportException("herdr closed the connection"));
        } catch (IOException | RuntimeException e) {
            failAll(e instanceof HerdrException he ? he
                    : new HerdrTransportException("read loop failed", e));
        }
    }

    private HerdrTransportException closedFor(String method) {
        var cause = closeCause;
        return cause != null
                ? new HerdrTransportException(method + ": connection closed (" + cause.getMessage() + ")", cause)
                : new HerdrTransportException(method + ": connection closed");
    }

    private void failAll(HerdrException cause) {
        closeCause = cause;
        closed = true;
        pending.values().forEach(f -> f.completeExceptionally(cause));
        pending.clear();
    }

    @Override
    public void close() {
        closed = true;
        try {
            transport.close();
        } catch (IOException ignored) {
        }
        // Deterministically fail in-flight calls rather than relying on the reader
        // loop noticing EOF (which the OS may delay or never deliver).
        failAll(new HerdrTransportException("connection closed"));
    }
}
