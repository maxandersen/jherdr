package dk.xam.jherdr;

import dk.xam.jherdr.protocol.HerdrConnection;
import dk.xam.jherdr.protocol.JherdrJson;
import java.time.Duration;

/** Event subscription factory. Each subscription opens a dedicated connection. */
public final class Events {
    private final Herdr herdr;

    Events(Herdr herdr) { this.herdr = herdr; }

    public EventSubscription subscribe(EventFilter filter) {
        var conn = HerdrConnection.open(herdr.socketPath());
        try {
            var params = JherdrJson.MAPPER.valueToTree(filter.toParams());
            var queue = conn.subscribe("events.subscribe", params, Duration.ofSeconds(10));
            return new EventSubscription(conn, queue);
        } catch (RuntimeException e) {
            conn.close();
            throw e;
        }
    }
}
