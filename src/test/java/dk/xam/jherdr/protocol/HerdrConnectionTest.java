package dk.xam.jherdr.protocol;

import dk.xam.jherdr.testing.FakeHerdrServer;
import org.junit.jupiter.api.Test;
import java.time.Duration;
import static org.junit.jupiter.api.Assertions.*;

class HerdrConnectionTest {
    @Test
    void callReturnsResult() throws Exception {
        try (var server = FakeHerdrServer.start()) {
            server.respond("ping", "{\"type\":\"pong\",\"version\":\"t\",\"protocol\":15}");
            try (var conn = HerdrConnection.open(server.socketPath())) {
                var result = conn.call("ping", null);
                assertEquals("pong", result.get("type").asText());
            }
        }
    }

    @Test
    void serverErrorBecomesHerdrErrorException() throws Exception {
        try (var server = FakeHerdrServer.start();
             var conn = HerdrConnection.open(server.socketPath())) {
            var e = assertThrows(HerdrErrorException.class, () -> conn.call("bogus.method", null));
            assertEquals("not_found", e.code());
        }
    }

    @Test
    void timeoutThrows() throws Exception {
        try (var server = FakeHerdrServer.start()) {
            server.onMethod("slow", (id, params, client) -> { /* never answer */ });
            try (var conn = HerdrConnection.open(server.socketPath())) {
                assertThrows(HerdrTimeoutException.class,
                        () -> conn.call("slow", null, Duration.ofMillis(100)));
            }
        }
    }

    @Test
    void interleavedCallsCorrelateById() throws Exception {
        try (var server = FakeHerdrServer.start()) {
            // answer "a" late, "b" immediately, so replies arrive out of request order
            server.onMethod("a", (id, params, client) -> Thread.startVirtualThread(() -> {
                try { Thread.sleep(150); } catch (InterruptedException ignored) {}
                client.sendLine("{\"id\":\"" + id + "\",\"result\":{\"type\":\"ok\",\"tag\":\"A\"}}");
            }));
            server.respond("b", "{\"type\":\"ok\",\"tag\":\"B\"}");
            try (var conn = HerdrConnection.open(server.socketPath())) {
                var fa = java.util.concurrent.CompletableFuture.supplyAsync(() -> conn.call("a", null));
                var fb = java.util.concurrent.CompletableFuture.supplyAsync(() -> conn.call("b", null));
                assertEquals("A", fa.join().get("tag").asText());
                assertEquals("B", fb.join().get("tag").asText());
            }
        }
    }

    @Test
    void serverDisconnectFailsPendingCalls() throws Exception {
        var server = FakeHerdrServer.start();
        server.onMethod("hang", (id, params, client) -> { /* no reply */ });
        try (var conn = HerdrConnection.open(server.socketPath())) {
            var f = java.util.concurrent.CompletableFuture.supplyAsync(() -> conn.call("hang", null));
            Thread.sleep(100);
            server.close();
            var e = assertThrows(java.util.concurrent.CompletionException.class, f::join);
            assertInstanceOf(HerdrTransportException.class, e.getCause());
        }
    }

    @Test
    void closeWhileCallInFlightFailsPromptly() throws Exception {
        try (var server = FakeHerdrServer.start()) {
            server.onMethod("hang", (id, params, client) -> { /* never reply */ });
            var conn = HerdrConnection.open(server.socketPath()); // 30s default timeout — a timeout cannot mask the result
            var f = java.util.concurrent.CompletableFuture.supplyAsync(() -> conn.call("hang", null));
            Thread.sleep(100);
            conn.close();
            // must complete well under the call timeout, and with a transport failure, not a timeout
            var e = assertThrows(java.util.concurrent.ExecutionException.class,
                    () -> f.get(2, java.util.concurrent.TimeUnit.SECONDS));
            assertInstanceOf(HerdrTransportException.class, e.getCause());
        }
    }

    @Test
    void subscriptionDeliversPushedEvents() throws Exception {
        try (var server = FakeHerdrServer.start()) {
            server.onMethod("events.subscribe", (id, params, client) -> {
                client.sendLine("{\"id\":\"" + id + "\",\"result\":{\"type\":\"subscription_started\"}}");
                client.sendLine("{\"id\":\"" + id + "\",\"event\":\"pane_focused\",\"data\":{\"type\":\"pane_focused\",\"pane_id\":\"p1\"}}");
                client.sendLine("{\"id\":\"" + id + "\",\"event\":\"pane_closed\",\"data\":{\"type\":\"pane_closed\",\"pane_id\":\"p1\"}}");
            });
            try (var conn = HerdrConnection.open(server.socketPath())) {
                var queue = conn.subscribe("events.subscribe",
                        JherdrJson.MAPPER.readTree("{\"subscriptions\":[{\"type\":\"pane.focused\"}]}"),
                        Duration.ofSeconds(2));
                var first = queue.poll(2, java.util.concurrent.TimeUnit.SECONDS);
                assertNotNull(first);
                assertEquals("pane_focused", first.get("event").asText());
                var second = queue.poll(2, java.util.concurrent.TimeUnit.SECONDS);
                assertEquals("pane_closed", second.get("event").asText());
            }
        }
    }
}
