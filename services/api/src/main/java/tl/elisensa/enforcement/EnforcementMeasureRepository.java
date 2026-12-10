package tl.elisensa.enforcement;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EnforcementMeasureRepository extends JpaRepository<EnforcementMeasure, UUID> {

    List<EnforcementMeasure> findByCaseIdOrderByOrderedOnAsc(UUID caseId);
}
