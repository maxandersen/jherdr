package dk.xam.jherdr.codegen;

import dk.xam.jherdr.api.params.OutputMatch;
import dk.xam.jherdr.api.params.Subscription;
import dk.xam.jherdr.api.results.ResponseResult;
import dk.xam.jherdr.protocol.JherdrJson;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Jackson round-trips through the REAL generated classes (built from schema/herdr-schema.json
 * at generate-sources). Pins the union discriminator in BOTH directions: outbound unions must
 * carry their type const on the wire, inbound unknowns must land in Unknown with the const captured.
 */
class GeneratedJsonTest {

    @Test
    void subscriptionVariantSerializesDiscriminator() throws Exception {
        String json = JherdrJson.MAPPER.writeValueAsString(new Subscription.PaneFocusedSub());
        assertTrue(json.contains("\"type\":\"pane.focused\""), json);
    }

    @Test
    void outputMatchVariantsSerializeDistinctly() throws Exception {
        String substring = JherdrJson.MAPPER.writeValueAsString(new OutputMatch.SubstringMatch("x"));
        assertTrue(substring.contains("\"type\":\"substring\""), substring);
        assertTrue(substring.contains("\"value\":\"x\""), substring);
        String regex = JherdrJson.MAPPER.writeValueAsString(new OutputMatch.RegexMatch("a.*b"));
        assertTrue(regex.contains("\"type\":\"regex\""), regex);
    }

    @Test
    void knownResultTypeDeserializesToVariant() throws Exception {
        var r = JherdrJson.MAPPER.readValue(
                "{\"type\":\"pane_info\",\"pane\":{\"pane_id\":\"p1\",\"workspace_id\":\"w1\",\"focused\":true,\"agent_status\":\"idle\"}}",
                ResponseResult.class);
        var info = assertInstanceOf(ResponseResult.PaneInfoResult.class, r);
        assertEquals("p1", info.pane().paneId().value());
    }

    @Test
    void unknownResultTypeLandsInUnknownWithTypeCaptured() throws Exception {
        var r = JherdrJson.MAPPER.readValue(
                "{\"type\":\"result_from_the_future\",\"x\":1}", ResponseResult.class);
        var unknown = assertInstanceOf(ResponseResult.Unknown.class, r);
        assertEquals("result_from_the_future", unknown.type());
    }
}
