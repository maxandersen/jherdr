package dk.xam.jherdr.protocol;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class EnvelopeTest {
    @Test
    void encodesRequestAsSingleLine() throws Exception {
        var params = JherdrJson.MAPPER.readTree("{\"text\":\"hi\\nthere\"}");
        String line = Envelope.encodeRequest("req_1", "pane.send_text", params);
        assertFalse(line.contains("\n"), "must be a single line");
        var back = JherdrJson.MAPPER.readTree(line);
        assertEquals("req_1", back.get("id").asText());
        assertEquals("pane.send_text", back.get("method").asText());
        assertEquals("hi\nthere", back.get("params").get("text").asText());
    }

    @Test
    void decodesResult() {
        var in = Envelope.decode("{\"id\":\"req_1\",\"result\":{\"type\":\"pong\",\"version\":\"x\",\"protocol\":15}}");
        assertEquals(Envelope.Kind.RESULT, in.kind());
        assertEquals("req_1", in.id());
        assertEquals("pong", in.result().get("type").asText());
    }

    @Test
    void decodesError() {
        var in = Envelope.decode("{\"id\":\"req_2\",\"error\":{\"code\":\"not_found\",\"message\":\"pane not found\"}}");
        assertEquals(Envelope.Kind.ERROR, in.kind());
        assertEquals("not_found", in.errorCode());
        assertEquals("pane not found", in.errorMessage());
    }

    @Test
    void errorWithoutMessageGetsFallback() {
        var in = Envelope.decode("{\"id\":\"req_3\",\"error\":{\"code\":\"not_found\"}}");
        assertEquals(Envelope.Kind.ERROR, in.kind());
        assertEquals("(no message)", in.errorMessage());
    }

    @Test
    void decodesPushedEvent() {
        var in = Envelope.decode("{\"id\":\"sub_1\",\"event\":\"pane_focused\",\"data\":{\"type\":\"pane_focused\"}}");
        assertEquals(Envelope.Kind.EVENT, in.kind());
        assertEquals("sub_1", in.id());
        assertEquals("pane_focused", in.event().get("event").asText());
    }

    @Test
    void garbageThrowsProtocolException() {
        assertThrows(HerdrProtocolException.class, () -> Envelope.decode("not json"));
        assertThrows(HerdrProtocolException.class, () -> Envelope.decode("{\"id\":\"x\"}"));
    }
}
