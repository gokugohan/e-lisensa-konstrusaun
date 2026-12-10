package tl.elisensa.enforcement;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** One line of an enforcement case's history (R17: who, when, why, which article). Append-only. */
@Entity
@Table(name = "enforcement_event")
public class EnforcementEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    private UUID caseId;
    private Instant at;
    private String actor;
    private String actorSubject;
    private String eventKey;
    private String note;
    private String article;

    protected EnforcementEvent() {}

    EnforcementEvent(UUID caseId, Instant at, String actor, String actorSubject, String eventKey, String note, String article) {
        this.caseId = caseId;
        this.at = at;
        this.actor = actor;
        this.actorSubject = actorSubject;
        this.eventKey = eventKey;
        this.note = note;
        this.article = article;
    }

    public Instant getAt() { return at; }
    public String getActor() { return actor; }
    public String getEventKey() { return eventKey; }
    public String getNote() { return note; }
    public String getArticle() { return article; }
}
