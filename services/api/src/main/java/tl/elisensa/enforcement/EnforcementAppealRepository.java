package tl.elisensa.enforcement;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EnforcementAppealRepository extends JpaRepository<EnforcementAppeal, UUID> {

    List<EnforcementAppeal> findByCaseIdOrderByFiledOnAscIdAsc(UUID caseId);
}
