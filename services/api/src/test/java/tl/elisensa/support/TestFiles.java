package tl.elisensa.support;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import tl.elisensa.applications.Application;
import tl.elisensa.applications.ApplicationService;
import tl.elisensa.documents.ChecklistService;
import tl.elisensa.documents.DocumentService;
import tl.elisensa.documents.DocumentStore;
import tl.elisensa.documents.VirusScanner;
import tl.elisensa.security.Caller;

/**
 * For integration tests that are not about storage: files kept in memory, a scanner that only knows the EICAR
 * test file, and {@link Docs} to upload the documents a stage requires. DocumentsIT uses real SeaweedFS instead.
 */
@TestConfiguration
public class TestFiles {

    public static final byte[] PDF = "%PDF-1.7\n1 0 obj << >> endobj\n%%EOF".getBytes(StandardCharsets.US_ASCII);

    @Bean @Primary
    DocumentStore inMemoryStore() {
        Map<String, byte[]> files = new ConcurrentHashMap<>();
        return new DocumentStore() {
            @Override public void put(String key, byte[] content, String contentType) { files.put(key, content); }
            @Override public void delete(String key) { files.remove(key); }
            @Override public InputStream get(String key) {
                byte[] b = files.get(key);
                if (b == null) throw new NoSuchElementException(key);
                return new ByteArrayInputStream(b);
            }
        };
    }

    @Bean @Primary
    VirusScanner eicarOnly() {
        return content -> new String(content, StandardCharsets.ISO_8859_1).contains("EICAR-STANDARD-ANTIVIRUS-TEST-FILE")
                ? "Eicar-Test-Signature" : null;
    }

    @Bean
    Docs docs(DocumentService documents, ChecklistService checklists, ApplicationService applications) {
        return new Docs(documents, checklists, applications);
    }

    /** Uploads every document of a stage that the checklist still lacks (a small PDF each). */
    public record Docs(DocumentService documents, ChecklistService checklists, ApplicationService applications) {
        public void complete(UUID applicationId, Caller owner, int stage) {
            Application a = applications.requireOwner(applicationId, owner);
            checklists.checklist(a, applications.regimeOf(a)).stream()
                    .filter(i -> i.stage() == stage && !i.uploaded())
                    .forEach(i -> documents.upload(applicationId, i.kind(), i.kind() + ".pdf", PDF, owner));
        }
    }
}
