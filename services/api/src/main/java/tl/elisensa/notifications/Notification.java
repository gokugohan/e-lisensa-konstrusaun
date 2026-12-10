package tl.elisensa.notifications;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/**
 * One notice, to a person (subject) or to a role's shared inbox. Also the outbox row for SMS / email senders to come
 * ({@code externalStatus} PENDING until one is configured).
 */
@Entity
@Table(name = "notification")
public class Notification {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    private String recipientSubject;
    private String recipientRole;
    private UUID applicationId;
    private String messageKey;
    private String params;
    private Instant createdAt;
    private Instant readAt;
    private String externalStatus = "PENDING";
    private String dedupeKey;

    protected Notification() {}

    Notification(String recipientSubject, String recipientRole, UUID applicationId, String messageKey, String params,
                 Instant createdAt, String dedupeKey) {
        this.recipientSubject = recipientSubject;
        this.recipientRole = recipientRole;
        this.applicationId = applicationId;
        this.messageKey = messageKey;
        this.params = params;
        this.createdAt = createdAt;
        this.dedupeKey = dedupeKey;
    }

    void markRead(Instant at) {
        if (readAt == null) readAt = at;
    }

    public UUID getId() { return id; }
    public String getRecipientSubject() { return recipientSubject; }
    public String getRecipientRole() { return recipientRole; }
    public UUID getApplicationId() { return applicationId; }
    public String getMessageKey() { return messageKey; }
    String getParams() { return params; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getReadAt() { return readAt; }
    public String getExternalStatus() { return externalStatus; }
}
