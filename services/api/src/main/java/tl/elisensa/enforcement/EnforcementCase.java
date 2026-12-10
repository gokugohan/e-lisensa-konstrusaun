package tl.elisensa.enforcement;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * An enforcement case (Law 1/2025): a finding on a plot, the stop order (embargo, art. 4), its confirmation within
 * 7 working days or lapse (art. 5(3)), and the decision within 3 months: legalise, correct or demolish (art. 7).
 */
@Entity
@Table(name = "enforcement_case")
public class EnforcementCase {

    /** NOT_CONFIRMED: the top official refused to confirm, with reasons (art. 5(5)). */
    public enum Status { STOP_ORDERED, CONFIRMED, NOT_CONFIRMED, LAPSED, DECIDED, CLOSED }
    public enum Measure { LEGALISE, CORRECT, DEMOLISH }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    private String reference;
    private String parcelCadastralId;
    private String location;
    @Enumerated(EnumType.STRING)
    private Offence finding;
    private String description;
    private UUID applicationId;
    @Enumerated(EnumType.STRING)
    private Status status = Status.STOP_ORDERED;
    private LocalDate stopOrderOn;
    private String issuedBy;
    private LocalDate confirmDueOn;
    private LocalDate confirmedOn;
    private String confirmedBy;
    private LocalDate decisionDueOn;
    @Enumerated(EnumType.STRING)
    private Measure decision;
    private String decisionNote;
    private LocalDate decisionDeadline;
    private LocalDate decidedOn;
    private String decidedBy;
    private UUID legalisationApplicationId;
    private LocalDate closedOn;
    private String closedNote;
    private String caseInstanceId;
    private String notConfirmedNote;
    private Instant foundAt;
    private String witnesses;
    private String worksState;

    @Version
    private long version;

    protected EnforcementCase() {}

    EnforcementCase(String reference, String parcelCadastralId, String location, Offence finding, String description,
                    UUID applicationId, LocalDate stopOrderOn, String issuedBy, LocalDate confirmDueOn) {
        this.reference = reference;
        this.parcelCadastralId = parcelCadastralId;
        this.location = location;
        this.finding = finding;
        this.description = description;
        this.applicationId = applicationId;
        this.stopOrderOn = stopOrderOn;
        this.issuedBy = issuedBy;
        this.confirmDueOn = confirmDueOn;
    }

    void linkCase(String caseInstanceId) { this.caseInstanceId = caseInstanceId; }

    void confirm(LocalDate on, String by, LocalDate decisionDue) {
        status = Status.CONFIRMED;
        confirmedOn = on;
        confirmedBy = by;
        decisionDueOn = decisionDue;
    }

    void lapse() { status = Status.LAPSED; }

    void notConfirm(String note) {
        status = Status.NOT_CONFIRMED;
        notConfirmedNote = note;
    }

    /** Art. 5(1)-(2): the details of the auto de notícia that the stop order does not already carry. */
    void report(Instant foundAt, String witnesses, String worksState) {
        this.foundAt = foundAt;
        this.witnesses = witnesses;
        this.worksState = worksState;
    }

    public Instant getFoundAt() { return foundAt; }
    public String getWitnesses() { return witnesses; }
    public String getWorksState() { return worksState; }
    public String getNotConfirmedNote() { return notConfirmedNote; }

    void decide(Measure measure, String note, LocalDate deadline, LocalDate on, String by) {
        status = Status.DECIDED;
        decision = measure;
        decisionNote = note;
        decisionDeadline = deadline;
        decidedOn = on;
        decidedBy = by;
    }

    void linkLegalisation(UUID applicationId) { this.legalisationApplicationId = applicationId; }

    void close(LocalDate on, String note) {
        status = Status.CLOSED;
        closedOn = on;
        closedNote = note;
    }

    public UUID getId() { return id; }
    public String getReference() { return reference; }
    public String getParcelCadastralId() { return parcelCadastralId; }
    public String getLocation() { return location; }
    public Offence getFinding() { return finding; }
    public String getDescription() { return description; }
    public UUID getApplicationId() { return applicationId; }
    public Status getStatus() { return status; }
    public LocalDate getStopOrderOn() { return stopOrderOn; }
    public LocalDate getConfirmDueOn() { return confirmDueOn; }
    public LocalDate getConfirmedOn() { return confirmedOn; }
    public LocalDate getDecisionDueOn() { return decisionDueOn; }
    public Measure getDecision() { return decision; }
    public String getDecisionNote() { return decisionNote; }
    public LocalDate getDecisionDeadline() { return decisionDeadline; }
    public LocalDate getDecidedOn() { return decidedOn; }
    public UUID getLegalisationApplicationId() { return legalisationApplicationId; }
    public LocalDate getClosedOn() { return closedOn; }
    public String getClosedNote() { return closedNote; }
    public String getCaseInstanceId() { return caseInstanceId; }
}
