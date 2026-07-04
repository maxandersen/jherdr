package dk.xam.jherdr.protocol;

import java.io.*;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.channels.Channels;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

public final class UnixSocketTransport implements HerdrTransport {
    private final SocketChannel channel;
    private final BufferedWriter out;
    private final BufferedReader in;

    public static UnixSocketTransport connect(Path socketPath) {
        try {
            var ch = SocketChannel.open(StandardProtocolFamily.UNIX);
            ch.connect(UnixDomainSocketAddress.of(socketPath));
            return new UnixSocketTransport(ch);
        } catch (IOException e) {
            throw new HerdrTransportException("cannot connect to herdr socket " + socketPath
                    + " (is herdr running?)", e);
        }
    }

    private UnixSocketTransport(SocketChannel channel) {
        this.channel = channel;
        this.out = new BufferedWriter(Channels.newWriter(channel, StandardCharsets.UTF_8));
        this.in = new BufferedReader(Channels.newReader(channel, StandardCharsets.UTF_8));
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
    public void close() throws IOException { channel.close(); }
}
