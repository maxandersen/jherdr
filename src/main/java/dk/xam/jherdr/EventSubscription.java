package dk.xam.jherdr;

import com.fasterxml.jackson.databind.JsonNode;
import dk.xam.jherdr.api.events.EventData;
import dk.xam.jherdr.protocol.HerdrConnection;
import dk.xam.jherdr.protocol.JherdrJson;
import java.util.Iterator;
import java.util.NoSuchElementException;
import java.util.concurrent.BlockingQueue;
import java.util.function.Consumer;

/** Blocking event stream. Iterate it, or attach a callback via {@link #onEvent}. */
public final class EventSubscription implements AutoCloseable, Iterable<EventData> {
    private final HerdrConnection connection;
    private final BlockingQueue<JsonNode> queue;
    private volatile boolean closed;

    EventSubscription(HerdrConnection connection, BlockingQueue<JsonNode> queue) {
        this.connection = connection;
        this.queue = queue;
    }

    private EventData decode(JsonNode pushed) {
        try {
            return JherdrJson.MAPPER.treeToValue(pushed.path("data"), EventData.class);
        } catch (com.fasterxml.jackson.core.JacksonException e) {
            return new EventData.Unknown(pushed.path("event").asText(null));
        }
    }

    /** Dispatches events to {@code consumer} on a virtual thread. Returns this for chaining. */
    public EventSubscription onEvent(Consumer<EventData> consumer) {
        Thread.startVirtualThread(() -> {
            try {
                while (!closed) consumer.accept(decode(queue.take()));
            } catch (InterruptedException ignored) {}
        });
        return this;
    }

    @Override
    public Iterator<EventData> iterator() {
        return new Iterator<>() {
            @Override public boolean hasNext() { return !closed; }
            @Override public EventData next() {
                try { return decode(queue.take()); }
                catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new NoSuchElementException("interrupted");
                }
            }
        };
    }

    @Override
    public void close() {
        closed = true;
        connection.close();
    }
}
