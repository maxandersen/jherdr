package dk.xam.jherdr.api.ids;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

public record WorkspaceId(@JsonValue String value) {
    @JsonCreator
    public static WorkspaceId of(String value) { return new WorkspaceId(value); }
    @Override public String toString() { return value; }
}
