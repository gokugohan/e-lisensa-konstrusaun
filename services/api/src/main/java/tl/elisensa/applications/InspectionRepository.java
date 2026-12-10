package tl.elisensa.applications;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InspectionRepository extends JpaRepository<Inspection, UUID> {

    /** The latest inspection of the case (a new one is made after corrections). */
    Optional<Inspection> findFirstByApplicationIdOrderByRequestedOnDescIdDesc(UUID applicationId);

    /** The inspection still waiting for its result (at most one: a new one is asked for only after a result). */
    Optional<Inspection> findFirstByApplicationIdAndResultIsNull(UUID applicationId);

    /** The inspection to show: the open one, else the latest decided one. */
    default Optional<Inspection> shown(UUID applicationId) {
        return findFirstByApplicationIdAndResultIsNull(applicationId)
                .or(() -> findFirstByApplicationIdOrderByRequestedOnDescIdDesc(applicationId));
    }
}
