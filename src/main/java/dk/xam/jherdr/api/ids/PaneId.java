package dk.xam.jherdr.api.ids;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

public record PaneId(@JsonValue String value) {
    @JsonCreator
    public static PaneId of(String value) { return new PaneId(value); }
    @Override public String toString() { return value; }
}
