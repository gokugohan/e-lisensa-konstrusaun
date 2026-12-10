package tl.elisensa.enforcement;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface EnforcementCaseRepository extends JpaRepository<EnforcementCase, UUID> {

    Optional<EnforcementCase> findByReference(String reference);

    List<EnforcementCase> findAllByOrderByStopOrderOnDescReferenceDesc();

    @Query(value = "select nextval('enforcement_reference_seq')", nativeQuery = true)
    long nextReference();
}
