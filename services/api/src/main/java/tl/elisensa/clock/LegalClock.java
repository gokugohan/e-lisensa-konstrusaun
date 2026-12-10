package tl.elisensa.clock;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.UUID;

/**
 * One running legal deadline for an application. Pauses are stored so the count stays exact
 * when the administration waits for the applicant (DL 9/2022, art. 13.º(3)).
 */
@Entity
@Table(name = "legal_clock")
public class LegalClock {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    private UUID applicationId;

    /** Null for the case clock; a body code for a consultation clock (art. 15(3)). */
    private String subject;

    @Enumerated(EnumType.STRING)
    private ClockKind kind;

    private LocalDate startedOn;
    private LocalDate pausedOn;
    private int pausedWorkingDays;
    /** Granted extension, in the clock's own unit (art. 16(1): months). */
    private int extension;
    private LocalDate stoppedOn;
    /** The case's own limit when the law leaves it to the licence (art. 25 works period); null = the law's. */
    private Integer customLimit;

    protected LegalClock() {}

    public LegalClock(UUID applicationId, ClockKind kind, LocalDate startedOn) {
        this(applicationId, kind, null, startedOn);
    }

    public LegalClock(UUID applicationId, ClockKind kind, String subject, LocalDate startedOn) {
        this.applicationId = applicationId;
        this.subject = subject;
        this.kind = kind;
        this.startedOn = startedOn;
    }

    public UUID getId() { return id; }
    public UUID getApplicationId() { return applicationId; }
    public String getSubject() { return subject; }
    public ClockKind getKind() { return kind; }
    public LocalDate getStartedOn() { return startedOn; }
    public LocalDate getPausedOn() { return pausedOn; }
    public int getPausedWorkingDays() { return pausedWorkingDays; }
    public int getExtension() { return extension; }
    /** The legal limit plus any granted extension. */
    public int limit() { return (customLimit != null ? customLimit : kind.limit) + extension; }

    void limitTo(int units) {
        this.customLimit = units;
    }
    public LocalDate getStoppedOn() { return stoppedOn; }
    public boolean isRunning() { return stoppedOn == null; }
    public boolean isPaused() { return pausedOn != null; }

    void pause(LocalDate on) {
        if (pausedOn == null) pausedOn = on;
    }

    void resume(int workingDaysPaused) {
        pausedWorkingDays += workingDaysPaused;
        pausedOn = null;
    }

    void extend(int units) {
        extension += units;
    }

    void stop(LocalDate on) {
        stoppedOn = on;
    }
}
