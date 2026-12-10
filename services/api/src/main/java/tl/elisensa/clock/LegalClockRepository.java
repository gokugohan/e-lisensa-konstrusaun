package tl.elisensa.clock;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LegalClockRepository extends JpaRepository<LegalClock, UUID> {

    /** The case clock: the one running clock without a subject. */
    Optional<LegalClock> findFirstByApplicationIdAndSubjectIsNullAndStoppedOnIsNullOrderByStartedOnDesc(UUID applicationId);

    /** A consultation clock of one body. */
    Optional<LegalClock> findFirstByApplicationIdAndSubjectAndStoppedOnIsNull(UUID applicationId, String subject);

    List<LegalClock> findByApplicationIdAndStoppedOnIsNull(UUID applicationId);

    List<LegalClock> findByStoppedOnIsNull();
}
