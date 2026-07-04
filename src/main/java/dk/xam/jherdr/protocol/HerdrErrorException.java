package dk.xam.jherdr.protocol;

public class HerdrErrorException extends HerdrException {
    private final String code;
    public HerdrErrorException(String code, String message) {
        super(code + ": " + message);
        this.code = code;
    }
    public String code() { return code; }
}
