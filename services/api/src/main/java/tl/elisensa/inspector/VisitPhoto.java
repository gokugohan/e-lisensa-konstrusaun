package tl.elisensa.inspector;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** A photo of a site visit: stored without its EXIF metadata; time and place kept as recorded by the app. */
@Entity
@Table(name = "visit_photo")
public class VisitPhoto {

    @Id
    private UUID id;
    private UUID visitId;
    private String storageKey;
    private String contentType;
    private long sizeBytes;
    private String sha256;
    private Instant takenAt;
    private BigDecimal latitude;
    private BigDecimal longitude;

    protected VisitPhoto() {}

    VisitPhoto(UUID id, UUID visitId, String storageKey, String contentType, long sizeBytes, String sha256, Instant takenAt,
               BigDecimal latitude, BigDecimal longitude) {
        this.id = id;
        this.visitId = visitId;
        this.storageKey = storageKey;
        this.contentType = contentType;
        this.sizeBytes = sizeBytes;
        this.sha256 = sha256;
        this.takenAt = takenAt;
        this.latitude = latitude;
        this.longitude = longitude;
    }

    public UUID getId() { return id; }
    public UUID getVisitId() { return visitId; }
    String getStorageKey() { return storageKey; }
    public String getContentType() { return contentType; }
    public long getSizeBytes() { return sizeBytes; }
    public Instant getTakenAt() { return takenAt; }
    public BigDecimal getLatitude() { return latitude; }
    public BigDecimal getLongitude() { return longitude; }
}
