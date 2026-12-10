package tl.elisensa.applications;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.LocalDate;
import java.util.UUID;

/**
 * The one extension of the technical-designs period an applicant may ask for (DL 9/2022, art. 16(1)).
 * An MOP technician grants or refuses it. Who grants and the maximum length are still to be confirmed by MOP.
 */
@Entity
@Table(name = "deadline_extension")
public class DeadlineExtension {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    private UUID applicationId;
    private String reason;
    private LocalDate requestedOn;
    private String requestedBy;
    private LocalDate decidedOn;
    private Boolean granted;
    private Integer grantedMonths;
    private String note;
    private String decidedBy;

    @Version
    private long version;

    protected DeadlineExtension() {}

    DeadlineExtension(UUID applicationId, String reason, LocalDate requestedOn, String requestedBy) {
        this.applicationId = applicationId;
        this.reason = reason;
        this.requestedOn = requestedOn;
        this.requestedBy = requestedBy;
    }

    void decide(boolean granted, Integer months, String note, String decidedBy, LocalDate on) {
        this.granted = granted;
        this.grantedMonths = granted ? months : null;
        this.note = note;
        this.decidedBy = decidedBy;
        this.decidedOn = on;
    }

    public UUID getApplicationId() { return applicationId; }
    public String getReason() { return reason; }
    public LocalDate getRequestedOn() { return requestedOn; }
    public LocalDate getDecidedOn() { return decidedOn; }
    public Boolean getGranted() { return granted; }
    public Integer getGrantedMonths() { return grantedMonths; }
    public String getNote() { return note; }
    public boolean isDecided() { return decidedOn != null; }
}
