package dk.xam.jherdr.protocol;

public class HerdrException extends RuntimeException {
    public HerdrException(String message) { super(message); }
    public HerdrException(String message, Throwable cause) { super(message, cause); }
}
