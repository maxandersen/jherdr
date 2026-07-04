package dk.xam.jherdr.api.ids;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

public record WorktreeId(@JsonValue String value) {
    @JsonCreator
    public static WorktreeId of(String value) { return new WorktreeId(value); }
    @Override public String toString() { return value; }
}
