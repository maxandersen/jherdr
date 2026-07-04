package dk.xam.jherdr.api.ids;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

public record AgentId(@JsonValue String value) {
    @JsonCreator
    public static AgentId of(String value) { return new AgentId(value); }
    @Override public String toString() { return value; }
}
