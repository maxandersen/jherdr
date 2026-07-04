package dk.xam.jherdr.api;

import com.fasterxml.jackson.databind.JsonNode;

/** What the generated HerdrApi needs from a connection: send one method call, get the result node. */
@FunctionalInterface
public interface ApiChannel {
    JsonNode call(String method, JsonNode params);
}
