package dk.xam.jherdr.api.ids;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

public record TabId(@JsonValue String value) {
    @JsonCreator
    public static TabId of(String value) { return new TabId(value); }
    @Override public String toString() { return value; }
}
