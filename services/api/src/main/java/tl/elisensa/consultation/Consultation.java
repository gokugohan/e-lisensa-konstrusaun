package tl.elisensa.consultation;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.LocalDate;
import java.util.UUID;

/** One request for an opinion to one external body, with its own 30-working-day clock (art. 15(3)). */
@Entity
@Table(name = "consultation")
public class Consultation {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    private UUID applicationId;

    @Enumerated(EnumType.STRING)
    private ConsultationBody body;

    private LocalDate sentOn;
    private LocalDate answeredOn;

    @Enumerated(EnumType.STRING)
    private Opinion result;

    private String note;
    private String answeredBy;

    @Version
    private long version;

    protected Consultation() {}

    Consultation(UUID applicationId, ConsultationBody body, LocalDate sentOn) {
        this.applicationId = applicationId;
        this.body = body;
        this.sentOn = sentOn;
    }

    /** Q3, art. 15: favourable because the body did not answer within 30 working days. */
    private boolean tacit;

    void answerTacitly(LocalDate on) {
        answer(Opinion.FAVOURABLE, null, "system", on);
        this.tacit = true;
    }

    public boolean isTacit() { return tacit; }

    void answer(Opinion result, String note, String answeredBy, LocalDate on) {
        this.result = result;
        this.note = note;
        this.answeredBy = answeredBy;
        this.answeredOn = on;
    }

    public UUID getId() { return id; }
    public UUID getApplicationId() { return applicationId; }
    public ConsultationBody getBody() { return body; }
    public LocalDate getSentOn() { return sentOn; }
    public LocalDate getAnsweredOn() { return answeredOn; }
    public Opinion getResult() { return result; }
    public String getNote() { return note; }
    public boolean isAnswered() { return answeredOn != null; }
}
