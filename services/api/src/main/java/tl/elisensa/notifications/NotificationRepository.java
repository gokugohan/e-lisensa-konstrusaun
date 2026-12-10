package tl.elisensa.notifications;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface NotificationRepository extends JpaRepository<Notification, UUID> {

    boolean existsByDedupeKey(String dedupeKey);

    /** A person's own notices and those of their roles' shared inboxes, newest first (at most 50). */
    @Query("""
            select n from Notification n
            where n.recipientSubject = :subject or n.recipientRole in :roles
            order by n.createdAt desc limit 50""")
    List<Notification> inbox(String subject, Collection<String> roles);
}
