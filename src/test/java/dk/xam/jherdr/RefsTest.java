package dk.xam.jherdr;

import dk.xam.jherdr.testing.FakeHerdrServer;
import org.junit.jupiter.api.Test;
import java.time.Duration;
import static org.junit.jupiter.api.Assertions.*;

class RefsTest {
    static final String PONG = "{\"type\":\"pong\",\"version\":\"t\",\"protocol\":15}";
    static final String WS = "{\"workspace_id\":\"w1\",\"number\":1,\"label\":\"myproj\",\"focused\":true,\"pane_count\":1,\"tab_count\":1,\"active_tab_id\":\"tb1\",\"agent_status\":\"idle\"}";
    static final String TAB = "{\"tab_id\":\"tb1\",\"workspace_id\":\"w1\",\"number\":1,\"label\":\"build\",\"focused\":true,\"pane_count\":1,\"agent_status\":\"idle\"}";
    static final String PANE = "{\"pane_id\":\"p1\",\"terminal_id\":\"t1\",\"workspace_id\":\"w1\",\"tab_id\":\"tb1\",\"focused\":true,\"agent_status\":\"idle\",\"revision\":1}";

    @Test
    void orCreateFindsExistingWorkspaceByLabel() throws Exception {
        try (var server = FakeHerdrServer.start()) {
            server.respond("ping", PONG);
            server.respond("workspace.list", "{\"type\":\"workspace_list\",\"workspaces\":[" + WS + "]}");
            try (var herdr = Herdr.connect(server.socketPath())) {
                var ws = herdr.workspace("myproj").orCreate();
                assertEquals("w1", ws.id().value());
            }
        }
    }

    @Test
    void orCreateCreatesWhenMissing() throws Exception {
        try (var server = FakeHerdrServer.start()) {
            server.respond("ping", PONG);
            server.respond("workspace.list", "{\"type\":\"workspace_list\",\"workspaces\":[]}");
            server.respond("workspace.create",
                    "{\"type\":\"workspace_created\",\"workspace\":" + WS + ",\"tab\":" + TAB + ",\"root_pane\":" + PANE + "}");
            try (var herdr = Herdr.connect(server.socketPath())) {
                var ws = herdr.workspace("myproj").orCreate();
                assertEquals("w1", ws.id().value());
                var created = server.receivedRequests().stream()
                        .filter(r -> r.get("method").asText().equals("workspace.create")).findFirst().orElseThrow();
                assertEquals("myproj", created.get("params").get("label").asText());
            }
        }
    }

    @Test
    void paneSendAndWait() throws Exception {
        try (var server = FakeHerdrServer.start()) {
            server.respond("ping", PONG);
            server.respond("pane.current", "{\"type\":\"pane_current\",\"pane\":" + PANE + "}");
            server.respond("pane.send_text", "{\"type\":\"ok\"}");
            // NOTE: OutputMatchedResult.read is typed as the ResponseResult.PaneReadResult union
            // variant (a generator name-collision with the standalone results.PaneReadResult), so
            // its JSON must carry the "pane_read" discriminator; its own inner "read" is optional.
            server.respond("pane.wait_for_output",
                    "{\"type\":\"output_matched\",\"pane_id\":\"p1\",\"revision\":2,\"matched_line\":\"BUILD SUCCESS\",\"read\":{\"type\":\"pane_read\"}}");
            try (var herdr = Herdr.connect(server.socketPath())) {
                var pane = herdr.currentPane();
                pane.sendLine("mvn -q verify");
                var match = pane.waitFor("BUILD SUCCESS", Duration.ofMinutes(5));
                assertEquals("BUILD SUCCESS", match.matchedLine());
            }
        }
    }
}
