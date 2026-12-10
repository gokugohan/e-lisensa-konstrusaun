package tl.elisensa.documents;

import java.util.List;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Storage, virus scanning and upload limits ({@code elisensa.files.*}). */
@ConfigurationProperties("elisensa.files")
public record FileProperties(S3 s3, Clamav clamav, long maxBytes) {

    public record S3(String endpoint, String accessKey, String secretKey, String bucket) {}

    public record Clamav(String host, int port, int timeoutMs) {}

    /** Document types and their stage ({@code elisensa.documents.kinds}); configuration per ADR 0008. */
    @ConfigurationProperties("elisensa.documents")
    public record DocumentKinds(Map<String, Integer> kinds, List<String> sharedWithBodies) {
        public DocumentKinds {
            sharedWithBodies = sharedWithBodies == null ? List.of() : List.copyOf(sharedWithBodies);
        }
    }
}
