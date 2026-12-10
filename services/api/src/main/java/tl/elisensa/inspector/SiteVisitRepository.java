package tl.elisensa.inspector;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SiteVisitRepository extends JpaRepository<SiteVisit, UUID> {

    List<SiteVisit> findByApplicationIdOrderByVisitedAtDesc(UUID applicationId);

    List<SiteVisit> findByEnforcementCaseIdOrderByVisitedAtDesc(UUID enforcementCaseId);
}
