package tl.elisensa.enforcement;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EnforcementEventRepository extends JpaRepository<EnforcementEvent, UUID> {

    List<EnforcementEvent> findByCaseIdOrderByAtAsc(UUID caseId);
}
