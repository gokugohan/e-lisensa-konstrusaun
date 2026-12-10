package tl.elisensa.documents;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import tl.elisensa.shared.ServiceUnavailableException;

/** The clamd INSTREAM protocol against a fake clamd, so the framing is checked without Docker. */
class ClamdScannerTest {

    /** Starts a one-shot fake clamd; it reads the whole stream, then answers what {@code reply} returns. */
    private static int fakeClamd(Function<byte[], String> reply, CompletableFuture<byte[]> received) throws Exception {
        ServerSocket server = new ServerSocket(0);
        Thread t = new Thread(() -> {
            try (server; Socket s = server.accept()) {
                DataInputStream in = new DataInputStream(s.getInputStream());
                byte[] cmd = new byte[10];
                in.readFully(cmd);
                assertThat(new String(cmd, StandardCharsets.US_ASCII)).isEqualTo("zINSTREAM\0");
                ByteArrayOutputStream body = new ByteArrayOutputStream();
                for (int len = in.readInt(); len > 0; len = in.readInt()) {
                    byte[] chunk = new byte[len];
                    in.readFully(chunk);
                    body.write(chunk);
                }
                received.complete(body.toByteArray());
                s.getOutputStream().write((reply.apply(body.toByteArray()) + "\0").getBytes(StandardCharsets.US_ASCII));
                s.getOutputStream().flush();
            } catch (Exception e) {
                received.completeExceptionally(e);
            }
        });
        t.start();
        return server.getLocalPort();
    }

    @Test
    void cleanFile_sendsAllBytesInChunks_andReturnsNoThreat() throws Exception {
        byte[] big = new byte[200_000]; // more than three 64 KB chunks
        for (int i = 0; i < big.length; i++) big[i] = (byte) i;
        var received = new CompletableFuture<byte[]>();
        int port = fakeClamd(b -> "stream: OK", received);

        assertThat(new ClamdScanner("localhost", port, 5000).findThreat(big)).isNull();
        assertThat(received.get()).isEqualTo(big);
    }

    @Test
    void infectedFile_returnsTheSignature() throws Exception {
        int port = fakeClamd(b -> "stream: Eicar-Test-Signature FOUND", new CompletableFuture<>());
        assertThat(new ClamdScanner("localhost", port, 5000).findThreat("x".getBytes())).isEqualTo("Eicar-Test-Signature");
    }

    @Test
    void anUnexpectedAnswer_isRefusedNotAccepted() throws Exception {
        int port = fakeClamd(b -> "INSTREAM size limit exceeded. ERROR", new CompletableFuture<>());
        assertThatThrownBy(() -> new ClamdScanner("localhost", port, 5000).findThreat("x".getBytes()))
                .isInstanceOf(ServiceUnavailableException.class).hasMessage("err.scanUnavailable");
    }

    @Test
    void scannerDown_failsClosed() throws Exception {
        int unused;
        try (ServerSocket s = new ServerSocket(0)) {
            unused = s.getLocalPort();
        }
        assertThatThrownBy(() -> new ClamdScanner("localhost", unused, 1000).findThreat("x".getBytes()))
                .isInstanceOf(ServiceUnavailableException.class).hasMessage("err.scanUnavailable");
    }
}
