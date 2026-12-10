package tl.elisensa.documents;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** One uploaded document of an application. Only virus-scanned files are recorded and stored. */
@Entity
@Table(name = "document")
public class Document {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    private UUID applicationId;
    private String kind;
    private short stage;
    private String fileName;
    private String contentType;
    private long sizeBytes;
    private String sha256;
    private String objectKey;
    private Instant uploadedOn;
    private String uploadedBy;
    private Instant removedOn;
    private String removedBy;

    protected Document() {}

    Document(UUID applicationId, String kind, int stage, String fileName, String contentType, long sizeBytes,
             String sha256, String objectKey, Instant uploadedOn, String uploadedBy) {
        this.applicationId = applicationId;
        this.kind = kind;
        this.stage = (short) stage;
        this.fileName = fileName;
        this.contentType = contentType;
        this.sizeBytes = sizeBytes;
        this.sha256 = sha256;
        this.objectKey = objectKey;
        this.uploadedOn = uploadedOn;
        this.uploadedBy = uploadedBy;
    }

    public UUID getId() { return id; }
    public UUID getApplicationId() { return applicationId; }
    public String getKind() { return kind; }
    public int getStage() { return stage; }
    public String getFileName() { return fileName; }
    public String getContentType() { return contentType; }
    public long getSizeBytes() { return sizeBytes; }
    public String getSha256() { return sha256; }
    public String getObjectKey() { return objectKey; }
    public Instant getUploadedOn() { return uploadedOn; }

    void remove(Instant on, String by) {
        this.removedOn = on;
        this.removedBy = by;
    }
}
