package tl.elisensa.applications;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DeadlineExtensionRepository extends JpaRepository<DeadlineExtension, UUID> {

    Optional<DeadlineExtension> findByApplicationId(UUID applicationId);
}
