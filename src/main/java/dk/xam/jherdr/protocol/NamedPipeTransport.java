package dk.xam.jherdr.protocol;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

/**
 * NDJSON transport over a Windows named pipe. Named pipes are accessible as
 * regular file paths ({@code \\.\pipe\herdr-...}) in Java.
 *
 * <p>Untested on Windows — built against the {@link HerdrTransport} contract
 * and the known named-pipe file semantics. Needs verification on a real
 * Windows herdr install.
 */
// ponytail: RandomAccessFile("rw") is the simplest JDK path to a duplex named pipe — no JNI, no libs.
// Upgrade to async FileChannel if blocking reads become a throughput problem.
public final class NamedPipeTransport implements HerdrTransport {
    private final RandomAccessFile pipe;
    private final BufferedWriter out;
    private final BufferedReader in;

    public static NamedPipeTransport connect(Path pipePath) {
        try {
            return new NamedPipeTransport(pipePath);
        } catch (IOException e) {
            throw new HerdrTransportException("cannot connect to herdr pipe " + pipePath
                    + " (is herdr running?)", e);
        }
    }

    private NamedPipeTransport(Path pipePath) throws IOException {
        this.pipe = new RandomAccessFile(pipePath.toString(), "rw");
        this.out = new BufferedWriter(new OutputStreamWriter(
                new FileOutputStream(pipe.getFD()), StandardCharsets.UTF_8));
        this.in = new BufferedReader(new InputStreamReader(
                new FileInputStream(pipe.getFD()), StandardCharsets.UTF_8));
    }

    @Override
    public synchronized void writeLine(String line) throws IOException {
        out.write(line);
        out.write('\n');
        out.flush();
    }

    @Override
    public String readLine() throws IOException { return in.readLine(); }

    @Override
    public void close() throws IOException { pipe.close(); }
}
