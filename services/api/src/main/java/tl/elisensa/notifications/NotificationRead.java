package tl.elisensa.notifications;

import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.time.Instant;
import java.util.UUID;

/** One person has read one notice of a role's shared inbox. */
@Entity
@Table(name = "notification_read")
public class NotificationRead {

    @Embeddable
    public record Key(UUID notificationId, String subject) implements Serializable {}

    @EmbeddedId
    private Key id;
    private Instant readAt;

    protected NotificationRead() {}

    NotificationRead(UUID notificationId, String subject, Instant readAt) {
        this.id = new Key(notificationId, subject);
        this.readAt = readAt;
    }
}
