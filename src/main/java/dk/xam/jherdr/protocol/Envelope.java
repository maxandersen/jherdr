package dk.xam.jherdr.protocol;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * The single place that encodes/decodes the herdr wire envelope.
 * Verified against schema/herdr-schema.json (request, success_response, error_response).
 * ASSUMPTION (integration-verified only): pushed subscription lines carry the
 * subscription's id plus event/data fields alongside it.
 */
public final class Envelope {
    public enum Kind { RESULT, ERROR, EVENT }

    /**
     * For EVENT, {@code event()} is the whole line (has "event" + "data" fields).
     * <p>Null-per-kind contract: for {@link Kind#RESULT} only {@code result} is set;
     * for {@link Kind#ERROR} only {@code errorCode}/{@code errorMessage};
     * for {@link Kind#EVENT} only {@code event}. All other accessors return null.
     */
    public record Incoming(String id, Kind kind, JsonNode result,
                           String errorCode, String errorMessage, JsonNode event) {}

    /**
     * The caller must not retain or mutate {@code params} after this call;
     * the node is placed into the request tree by reference.
     */
    public static String encodeRequest(String id, String method, JsonNode params) {
        ObjectNode n = JherdrJson.MAPPER.createObjectNode();
        n.put("id", id).put("method", method);
        n.set("params", params == null ? JherdrJson.MAPPER.createObjectNode() : params);
        return n.toString();
    }

    public static Incoming decode(String line) {
        JsonNode n;
        try {
            n = JherdrJson.MAPPER.readTree(line);
        } catch (Exception e) {
            throw new HerdrProtocolException("unparseable line from server: " + abbreviate(line), e);
        }
        if (n == null || !n.isObject()) throw new HerdrProtocolException("non-object line: " + abbreviate(line));
        String id = n.path("id").asText(null);
        if (n.has("error")) {
            JsonNode err = n.get("error");
            return new Incoming(id, Kind.ERROR, null,
                    err.path("code").asText("unknown"), err.path("message").asText("(no message)"), null);
        }
        if (n.has("result")) return new Incoming(id, Kind.RESULT, n.get("result"), null, null, null);
        if (n.has("event")) return new Incoming(id, Kind.EVENT, null, null, null, n);
        throw new HerdrProtocolException("line is neither result, error nor event: " + abbreviate(line));
    }

    private static String abbreviate(String s) {
        return s.length() > 200 ? s.substring(0, 200) + "…" : s;
    }

    private Envelope() {}
}
