package tl.elisensa.applications;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.LocalDate;
import java.util.UUID;

/** Art. 30: the one extension of the works period (at most half of it), asked by the holder. */
@Entity
@Table(name = "works_extension")
public class WorksExtension {

    @Id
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

    protected WorksExtension() {}

    WorksExtension(UUID applicationId, String reason, LocalDate requestedOn, String requestedBy) {
        this.applicationId = applicationId;
        this.reason = reason;
        this.requestedOn = requestedOn;
        this.requestedBy = requestedBy;
    }

    void decide(boolean granted, Integer months, String note, String by, LocalDate on) {
        this.granted = granted;
        this.grantedMonths = months;
        this.note = note;
        this.decidedBy = by;
        this.decidedOn = on;
    }

    public LocalDate getRequestedOn() { return requestedOn; }
    public String getReason() { return reason; }
    public LocalDate getDecidedOn() { return decidedOn; }
    public Boolean getGranted() { return granted; }
    public Integer getGrantedMonths() { return grantedMonths; }
    public String getNote() { return note; }

    /** Months added to the works period (0 unless granted). */
    int addedMonths() {
        return Boolean.TRUE.equals(granted) && grantedMonths != null ? grantedMonths : 0;
    }
}
