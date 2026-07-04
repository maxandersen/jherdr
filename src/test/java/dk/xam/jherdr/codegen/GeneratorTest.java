package dk.xam.jherdr.codegen;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import static org.junit.jupiter.api.Assertions.*;

class GeneratorTest {
    @TempDir Path out;
    Path base;

    @BeforeEach
    void generate() throws Exception {
        Path schema = Path.of("src/test/resources/fixture-schema.json");
        Path mapping = Files.writeString(out.resolve("m.properties"),
                "ping=pong\npane.send_text=ok\n");
        GenerateHerdrProtocol.main(new String[]{schema.toString(), out.toString(), mapping.toString()});
        base = out.resolve("dk/xam/jherdr/api");
    }

    String read(String rel) throws Exception { return Files.readString(base.resolve(rel)); }

    @Test void everyFileHasHeader() throws Exception {
        try (var files = Files.walk(out)) {
            files.filter(p -> p.toString().endsWith(".java")).forEach(p -> {
                try { assertTrue(Files.readString(p).startsWith("// Generated from herdr api schema --json. Do not edit by hand."), p.toString()); }
                catch (Exception e) { fail(e); }
            });
        }
    }

    @Test void paramsRecordUsesIdWrapperAndJsonProperty() throws Exception {
        String src = read("params/PaneSendTextParams.java");
        assertTrue(src.contains("public record PaneSendTextParams("));
        assertTrue(src.contains("@JsonProperty(\"pane_id\") PaneId paneId"));
        assertTrue(src.contains("Long lines"), "nullable integer → boxed Long");
    }

    @Test void enumGetsUnknownFallback() throws Exception {
        String src = read("results/AgentStatus.java");
        assertTrue(src.contains("public enum AgentStatus"));
        assertTrue(src.contains("@JsonEnumDefaultValue"));
        assertTrue(src.contains("UNKNOWN"));
        assertTrue(src.contains("@JsonProperty(\"idle\") IDLE"));
    }

    @Test void unionBecomesSealedInterfaceWithJacksonPolymorphism() throws Exception {
        String src = read("results/ResponseResult.java");
        assertTrue(src.contains("public sealed interface ResponseResult"));
        assertTrue(src.contains("@JsonTypeInfo"));
        assertTrue(src.contains("include = JsonTypeInfo.As.PROPERTY"),
                "must be As.PROPERTY — EXISTING_PROPERTY drops the discriminator on serialize");
        assertTrue(src.contains("visible = true"), "Unknown.type capture needs visible = true");
        assertTrue(src.contains("property = \"type\""));
        assertTrue(src.contains("defaultImpl = ResponseResult.Unknown.class"));
        assertTrue(src.contains("record PongResult("));
        assertTrue(src.contains("record PaneInfoResult("));
        assertTrue(src.contains("record OkResult("));
        assertTrue(src.contains("record Unknown("));
    }

    @Test void apiHasNamespacedTypedMethods() throws Exception {
        String src = read("HerdrApi.java");
        assertTrue(src.contains("public ResponseResult.PongResult ping("));
        assertTrue(src.contains("public final class Pane"));
        assertTrue(src.contains("public ResponseResult.OkResult sendText(PaneSendTextParams"));
        assertTrue(src.contains("\"pane.send_text\""));
    }

    @Test void protocolConstantEmitted() throws Exception {
        assertTrue(read("HerdrProtocol.java").contains("public static final int PROTOCOL = 15;"));
    }

    @Test void unmappedMethodFallsBackToResponseResult() throws Exception {
        Path out2 = Files.createTempDirectory("gen2");
        Path empty = Files.writeString(out2.resolve("empty.properties"), "");
        GenerateHerdrProtocol.main(new String[]{"src/test/resources/fixture-schema.json", out2.toString(), empty.toString()});
        String src = Files.readString(out2.resolve("dk/xam/jherdr/api/HerdrApi.java"));
        assertTrue(src.contains("public ResponseResult ping("));
    }

    @Test void mappingToNonexistentResultFailsGeneration() throws Exception {
        Path out2 = Files.createTempDirectory("gen3");
        Path bad = Files.writeString(out2.resolve("bad.properties"), "ping=no_such_result\n");
        assertThrows(IllegalStateException.class, () -> GenerateHerdrProtocol.main(
                new String[]{"src/test/resources/fixture-schema.json", out2.toString(), bad.toString()}));
    }

    @Test void mappingUnknownMethodFailsGeneration() throws Exception {
        Path out2 = Files.createTempDirectory("gen4");
        Path bad = Files.writeString(out2.resolve("bad.properties"), "bogus.method=pong\n");
        assertThrows(IllegalStateException.class, () -> GenerateHerdrProtocol.main(
                new String[]{"src/test/resources/fixture-schema.json", out2.toString(), bad.toString()}));
    }

    @Test void unionDiscriminatedByEventProperty() throws Exception {
        String src = read("subevents/SubscriptionEventData.java");
        assertTrue(src.contains("property = \"event\""), "discriminator must be the shared const prop, not always \"type\"");
        assertTrue(src.contains("include = JsonTypeInfo.As.PROPERTY"));
        assertTrue(src.contains("record PaneOutputMatchedEvent("));
        assertTrue(src.contains("name = \"pane.output_matched\""));
        assertTrue(src.contains("record Unknown(@JsonProperty(\"event\") String event)"));
    }

    @Test void collidingVariantNamesGetDisambiguated() throws Exception {
        // fixture Subscription has consts "pane.focused" and "pane_focused" — both pascal to PaneFocusedSub
        String src = read("params/Subscription.java");
        assertTrue(src.contains("record PaneFocusedSub("));
        assertTrue(src.contains("record PaneFocusedSub_("));
        assertTrue(src.contains("name = \"pane.focused\""));
        assertTrue(src.contains("name = \"pane_focused\""));
    }

    @Test void referenceToSkippedDefFailsGeneration() throws Exception {
        Path out2 = Files.createTempDirectory("gen5");
        Path schema = Files.writeString(out2.resolve("s.json"), """
                { "protocol": 1, "schema_version": 1, "schemas": {
                    "request": { "$defs": {}, "oneOf": [], "type": "object" },
                    "success_response": { "$defs": {
                        "Weird": { "anyOf": [ { "type": "string" }, { "type": "integer" } ] },
                        "Holder": { "properties": { "w": { "$ref": "#/schemas/success_response/$defs/Weird" } }, "type": "object" }
                    }, "type": "object" },
                    "event": { "$defs": {}, "type": "object" },
                    "subscription_event": { "$defs": {}, "type": "object" } } }
                """);
        Path empty = Files.writeString(out2.resolve("empty.properties"), "");
        var e = assertThrows(IllegalStateException.class, () -> GenerateHerdrProtocol.main(
                new String[]{schema.toString(), out2.toString(), empty.toString()}));
        assertTrue(e.getMessage().contains("Weird"), e.getMessage());
        assertTrue(e.getMessage().contains("success_response"), e.getMessage());
    }
}
