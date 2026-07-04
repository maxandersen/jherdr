package dk.xam.jherdr.api;

import dk.xam.jherdr.api.ids.PaneId;
import dk.xam.jherdr.api.params.PaneSendTextParams;
import dk.xam.jherdr.api.params.PaneTarget;
import dk.xam.jherdr.api.results.ResponseResult;
import dk.xam.jherdr.protocol.HerdrConnection;
import dk.xam.jherdr.testing.FakeHerdrServer;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class HerdrApiRoundTripTest {
    // NOTE: check the generated PaneTarget/PaneSendTextParams component order in
    // target/generated-sources/jherdr before writing constructors here.

    @Test
    void typedCallSerializesMethodAndParams() throws Exception {
        try (var server = FakeHerdrServer.start()) {
            server.respond("pane.send_text", "{\"type\":\"ok\"}");
            try (var conn = HerdrConnection.open(server.socketPath())) {
                var api = new HerdrApi(conn::call);
                var ok = api.pane().sendText(new PaneSendTextParams(new PaneId("p1"), "ls\n"));
                assertInstanceOf(ResponseResult.OkResult.class, ok);
                var sent = server.receivedRequests().get(0);
                assertEquals("pane.send_text", sent.get("method").asText());
                assertEquals("p1", sent.get("params").get("pane_id").asText());
            }
        }
    }

    @Test
    void resultWithUnknownFieldsAndUnknownTypeSurvives() throws Exception {
        try (var server = FakeHerdrServer.start()) {
            server.respond("pane.get",
                    "{\"type\":\"pane_info\",\"pane\":{\"pane_id\":\"p1\",\"terminal_id\":\"t1\",\"workspace_id\":\"w1\",\"tab_id\":\"tb1\",\"focused\":true,\"agent_status\":\"some_future_status\",\"revision\":1,\"brand_new\":true}}");
            server.respond("server.stop", "{\"type\":\"result_from_the_future\",\"x\":1}");
            try (var conn = HerdrConnection.open(server.socketPath())) {
                var api = new HerdrApi(conn::call);
                var info = api.pane().get(new PaneTarget(new PaneId("p1")));
                assertEquals("p1", info.pane().paneId().value());
                // unknown enum value → UNKNOWN, not an exception
                assertEquals(dk.xam.jherdr.api.results.AgentStatus.UNKNOWN, info.pane().agentStatus());
                // unmapped method returning unknown result type → ResponseResult.Unknown
                var r = api.server().stop(new dk.xam.jherdr.api.params.EmptyParams());
                assertInstanceOf(ResponseResult.Unknown.class, r);
            }
        }
    }
}
