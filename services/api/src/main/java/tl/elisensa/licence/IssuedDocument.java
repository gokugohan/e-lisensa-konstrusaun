package tl.elisensa.licence;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** One archived official PDF: stored once at issue, never rebuilt (arts. 26, 27, 43). */
@Entity
@Table(name = "issued_document")
public class IssuedDocument {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    private UUID applicationId;

    @Enumerated(EnumType.STRING)
    private LicenceDocumentService.Kind kind;

    private String storageKey;
    private String sha256;
    private long sizeBytes;
    private Instant archivedAt;

    protected IssuedDocument() {}

    IssuedDocument(UUID applicationId, LicenceDocumentService.Kind kind, String storageKey, String sha256, long sizeBytes,
                   Instant archivedAt) {
        this.applicationId = applicationId;
        this.kind = kind;
        this.storageKey = storageKey;
        this.sha256 = sha256;
        this.sizeBytes = sizeBytes;
        this.archivedAt = archivedAt;
    }

    public String getStorageKey() { return storageKey; }
    public String getSha256() { return sha256; }
    public long getSizeBytes() { return sizeBytes; }
}
