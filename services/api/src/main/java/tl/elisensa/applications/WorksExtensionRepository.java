package tl.elisensa.applications;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WorksExtensionRepository extends JpaRepository<WorksExtension, UUID> {}
