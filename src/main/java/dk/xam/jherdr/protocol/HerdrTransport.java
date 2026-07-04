package dk.xam.jherdr.protocol;

import java.io.Closeable;
import java.io.IOException;

/** One NDJSON byte stream to a herdr server. Implementations: unix sockets; Windows named pipes later. */
public interface HerdrTransport extends Closeable {
    /** Writes one line (LF appended) and flushes. */
    void writeLine(String line) throws IOException;
    /** Blocks for the next line; null on orderly EOF. */
    String readLine() throws IOException;
}
