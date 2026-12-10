package tl.elisensa.documents;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import org.springframework.stereotype.Component;
import tl.elisensa.shared.ServiceUnavailableException;

/**
 * ClamAV over the clamd INSTREAM protocol (TCP 3310): "zINSTREAM\0", then chunks of [4-byte length][bytes],
 * then a zero length. Reply: "stream: OK" or "stream: &lt;signature&gt; FOUND". No extra library needed.
 */
@Component
class ClamdScanner implements VirusScanner {

    private static final int CHUNK = 64 * 1024;

    private final String host;
    private final int port;
    private final int timeoutMs;

    @org.springframework.beans.factory.annotation.Autowired
    ClamdScanner(FileProperties props) {
        this(props.clamav().host(), props.clamav().port(), props.clamav().timeoutMs());
    }

    ClamdScanner(String host, int port, int timeoutMs) {
        this.host = host;
        this.port = port;
        this.timeoutMs = timeoutMs;
    }

    @Override
    public String findThreat(byte[] content) {
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress(host, port), timeoutMs);
            s.setSoTimeout(timeoutMs);
            DataOutputStream out = new DataOutputStream(s.getOutputStream());
            out.write("zINSTREAM\0".getBytes(StandardCharsets.US_ASCII));
            for (int off = 0; off < content.length; off += CHUNK) {
                int len = Math.min(CHUNK, content.length - off);
                out.writeInt(len);
                out.write(content, off, len);
            }
            out.writeInt(0);
            out.flush();
            return parse(readReply(s.getInputStream()));
        } catch (IOException e) {
            throw new ServiceUnavailableException("err.scanUnavailable", e);
        }
    }

    /** clamd's own liveness command: "zPING" answers "PONG". */
    @Override
    public boolean healthy() {
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress(host, port), timeoutMs);
            s.setSoTimeout(timeoutMs);
            s.getOutputStream().write("zPING\0".getBytes(StandardCharsets.US_ASCII));
            s.getOutputStream().flush();
            return readReply(s.getInputStream()).strip().equals("PONG");
        } catch (IOException e) {
            return false;
        }
    }

    static String parse(String reply) {
        String r = reply.strip();
        if (r.endsWith(" OK")) return null;
        if (r.endsWith(" FOUND")) {
            String body = r.substring(r.indexOf(':') + 1, r.length() - " FOUND".length()).strip();
            return body.isEmpty() ? "unknown" : body;
        }
        // "INSTREAM size limit exceeded. ERROR" and anything unexpected: do not accept the file.
        throw new ServiceUnavailableException("err.scanUnavailable", new IOException("clamd: " + r));
    }

    private static String readReply(InputStream in) throws IOException {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        int b;
        while ((b = in.read()) != -1 && b != 0) buf.write(b);
        return buf.toString(StandardCharsets.US_ASCII);
    }
}
