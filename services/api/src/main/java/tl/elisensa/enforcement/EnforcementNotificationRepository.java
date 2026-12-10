package tl.elisensa.enforcement;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EnforcementNotificationRepository extends JpaRepository<EnforcementNotification, UUID> {

    List<EnforcementNotification> findByCaseIdOrderByNotifiedOnAscIdAsc(UUID caseId);
}
