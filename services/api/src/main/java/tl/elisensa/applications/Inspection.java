package tl.elisensa.applications;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.LocalDate;
import java.util.UUID;
import tl.elisensa.applications.ApplicationDtos.InspectionView;

/**
 * One final inspection (vistoria, DL 9/2022 arts. 38-39): asked for by the holder, scheduled by MOP at least
 * 15 working days ahead (the committee is notified), then approved or sent back for corrections.
 * After corrections the holder asks again and a new row is made, so the history stays complete.
 */
@Entity
@Table(name = "inspection")
public class Inspection {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    private UUID applicationId;
    private LocalDate requestedOn;
    private LocalDate scheduledFor;
    private String committee;
    private String scheduledBy;
    private String result;
    private String note;
    private LocalDate decidedOn;
    private String decidedBy;

    @Version
    private long version;

    protected Inspection() {}

    Inspection(UUID applicationId, LocalDate requestedOn) {
        this.applicationId = applicationId;
        this.requestedOn = requestedOn;
    }

    void schedule(LocalDate date, String committee, String by) {
        this.scheduledFor = date;
        this.committee = committee;
        this.scheduledBy = by;
    }

    void decide(String result, String note, LocalDate on, String by) {
        this.result = result;
        this.note = note;
        this.decidedOn = on;
        this.decidedBy = by;
    }

    public UUID getApplicationId() { return applicationId; }
    public LocalDate getRequestedOn() { return requestedOn; }
    public LocalDate getScheduledFor() { return scheduledFor; }
    public String getResult() { return result; }

    InspectionView view() {
        return new InspectionView(requestedOn, scheduledFor, committee, result, note, decidedOn);
    }
}
