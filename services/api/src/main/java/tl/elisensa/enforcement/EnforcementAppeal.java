package tl.elisensa.enforcement;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.UUID;

/** A complaint, hierarchical appeal or court action against an enforcement act, and its outcome (Law 1/2025 art. 15). */
@Entity
@Table(name = "enforcement_appeal")
public class EnforcementAppeal {

    public enum Kind { COMPLAINT, HIERARCHICAL_APPEAL, COURT }
    public enum Outcome { PENDING, ACCEPTED, PARTLY_ACCEPTED, REJECTED }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    private UUID caseId;
    @Enumerated(EnumType.STRING)
    private Kind kind;
    private String against;
    private LocalDate filedOn;
    private String note;
    @Enumerated(EnumType.STRING)
    private Outcome outcome = Outcome.PENDING;
    private LocalDate decidedOn;
    private String decisionNote;
    private String recordedBy;
    private String decidedBy;

    protected EnforcementAppeal() {}

    EnforcementAppeal(UUID caseId, Kind kind, String against, LocalDate filedOn, String note, String recordedBy) {
        this.caseId = caseId;
        this.kind = kind;
        this.against = against;
        this.filedOn = filedOn;
        this.note = note;
        this.recordedBy = recordedBy;
    }

    void decide(Outcome outcome, LocalDate on, String note, String by) {
        this.outcome = outcome;
        this.decidedOn = on;
        this.decisionNote = note;
        this.decidedBy = by;
    }

    public UUID getId() { return id; }
    public UUID getCaseId() { return caseId; }
    public Kind getKind() { return kind; }
    public String getAgainst() { return against; }
    public LocalDate getFiledOn() { return filedOn; }
    public String getNote() { return note; }
    public Outcome getOutcome() { return outcome; }
    public LocalDate getDecidedOn() { return decidedOn; }
    public String getDecisionNote() { return decisionNote; }
}
