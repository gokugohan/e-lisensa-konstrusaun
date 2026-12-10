package tl.elisensa.audit;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Append-only record of every change to a case: who, when, what, why, and the legal basis. */
@Entity
@Table(name = "audit_event")
public class AuditEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    /** Database-assigned insertion order; breaks ties between events with the same timestamp. */
    @Column(insertable = false, updatable = false)
    private Long seq;

    private UUID applicationId;
    private Instant at;
    /** applicant | officer | system | external-body */
    private String actor;
    /** Opaque Keycloak subject of the logged-in user; null for system events. Not exposed by the API. */
    private String actorSubject;
    /** Event key, translated by the frontend, e.g. "ev.submitted". */
    private String eventKey;
    private String note;
    private String article;

    protected AuditEvent() {}

    public AuditEvent(UUID applicationId, Instant at, String actor, String actorSubject, String eventKey, String note, String article) {
        this.applicationId = applicationId;
        this.at = at;
        this.actor = actor;
        this.actorSubject = actorSubject;
        this.eventKey = eventKey;
        this.note = note;
        this.article = article;
    }

    public UUID getId() { return id; }
    public UUID getApplicationId() { return applicationId; }
    public Instant getAt() { return at; }
    public String getActor() { return actor; }
    public String getActorSubject() { return actorSubject; }
    public String getEventKey() { return eventKey; }
    public String getNote() { return note; }
    public String getArticle() { return article; }
}
