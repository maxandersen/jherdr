package dk.xam.jherdr;

import dk.xam.jherdr.api.events.EventData;
import dk.xam.jherdr.testing.FakeHerdrServer;
import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import static org.junit.jupiter.api.Assertions.*;

class EventsTest {
    static final String PONG = "{\"type\":\"pong\",\"version\":\"t\",\"protocol\":15}";

    private FakeHerdrServer serverWithEvents() throws Exception {
        var server = FakeHerdrServer.start();
        server.respond("ping", PONG);
        server.onMethod("events.subscribe", (id, params, client) -> {
            client.sendLine("{\"id\":\"" + id + "\",\"result\":{\"type\":\"subscription_started\"}}");
            client.sendLine("{\"id\":\"" + id + "\",\"event\":\"pane_focused\",\"data\":{\"type\":\"pane_focused\",\"pane_id\":\"p1\",\"workspace_id\":\"w1\"}}");
            client.sendLine("{\"id\":\"" + id + "\",\"event\":\"totally_new_event\",\"data\":{\"type\":\"totally_new_event\"}}");
        });
        return server;
    }

    @Test
    void iterableDeliveryWithUnknownTolerance() throws Exception {
        try (var server = serverWithEvents();
             var herdr = Herdr.connect(server.socketPath());
             var sub = herdr.events().subscribe(EventFilter.panes())) {
            var seen = new ArrayList<EventData>();
            for (var ev : sub) {
                seen.add(ev);
                if (seen.size() == 2) break;
            }
            assertInstanceOf(EventData.PaneFocusedEvent.class, seen.get(0));
            assertInstanceOf(EventData.Unknown.class, seen.get(1));
        }
    }

    @Test
    void callbackDelivery() throws Exception {
        try (var server = serverWithEvents();
             var herdr = Herdr.connect(server.socketPath())) {
            var latch = new CountDownLatch(2);
            try (var sub = herdr.events().subscribe(EventFilter.panes()).onEvent(ev -> latch.countDown())) {
                assertTrue(latch.await(2, TimeUnit.SECONDS));
            }
        }
    }
}
