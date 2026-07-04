package dk.xam.jherdr.protocol;

public class HerdrTimeoutException extends HerdrException {
    public HerdrTimeoutException(String message) { super(message); }
    public HerdrTimeoutException(String message, Throwable cause) { super(message, cause); }
}
