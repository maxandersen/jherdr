package dk.xam.jherdr.testing;

import org.junit.jupiter.api.Test;
import java.io.*;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.channels.Channels;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import static org.junit.jupiter.api.Assertions.*;

class FakeHerdrServerTest {
    @Test
    void scriptedResponseAndPush() throws Exception {
        try (var server = FakeHerdrServer.start()) {
            server.onMethod("ping", (id, params, client) ->
                    client.sendLine("{\"id\":\"" + id + "\",\"result\":{\"type\":\"pong\",\"version\":\"t\",\"protocol\":15}}"));

            try (var ch = SocketChannel.open(StandardProtocolFamily.UNIX)) {
                ch.connect(UnixDomainSocketAddress.of(server.socketPath()));
                var out = new BufferedWriter(Channels.newWriter(ch, StandardCharsets.UTF_8));
                var in = new BufferedReader(Channels.newReader(ch, StandardCharsets.UTF_8));
                out.write("{\"id\":\"req_1\",\"method\":\"ping\",\"params\":{}}\n");
                out.flush();
                assertTrue(in.readLine().contains("\"pong\""));

                // unknown method → not_found error
                out.write("{\"id\":\"req_2\",\"method\":\"nope\",\"params\":{}}\n");
                out.flush();
                assertTrue(in.readLine().contains("not_found"));
            }
            assertEquals(2, server.receivedRequests().size());
        }
    }
}
