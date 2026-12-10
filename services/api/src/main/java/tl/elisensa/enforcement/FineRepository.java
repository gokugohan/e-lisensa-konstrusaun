package tl.elisensa.enforcement;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FineRepository extends JpaRepository<Fine, UUID> {

    List<Fine> findByCaseIdOrderByIssuedOnAsc(UUID caseId);
}
