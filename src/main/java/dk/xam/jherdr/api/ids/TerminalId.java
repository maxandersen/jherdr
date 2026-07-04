package dk.xam.jherdr.api.ids;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

public record TerminalId(@JsonValue String value) {
    @JsonCreator
    public static TerminalId of(String value) { return new TerminalId(value); }
    @Override public String toString() { return value; }
}
