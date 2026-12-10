package tl.elisensa.notifications;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface NotificationReadRepository extends JpaRepository<NotificationRead, NotificationRead.Key> {

    /** Which of these notices this person has read. */
    @Query("select r.id.notificationId from NotificationRead r where r.id.subject = :subject and r.id.notificationId in :ids")
    List<UUID> readBy(String subject, Collection<UUID> ids);
}
