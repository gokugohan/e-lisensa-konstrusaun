package tl.elisensa.admin;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** One administrative change (users, roles, holidays) with who, when and why (ADR 0028). */
@Entity
@Table(name = "admin_event")
public class AdminEvent {

    @Id
    private UUID id;
    private Instant at;
    private String actorSubject;
    private String actorName;
    private String action;
    private String target;
    private String detail;

    protected AdminEvent() {}

    AdminEvent(Instant at, String actorSubject, String actorName, String action, String target, String detail) {
        this.id = UUID.randomUUID();
        this.at = at;
        this.actorSubject = actorSubject;
        this.actorName = actorName;
        this.action = action;
        this.target = target;
        this.detail = detail;
    }

    public Instant getAt() { return at; }
    public String getActorName() { return actorName; }
    public String getAction() { return action; }
    public String getTarget() { return target; }
    public String getDetail() { return detail; }
}
