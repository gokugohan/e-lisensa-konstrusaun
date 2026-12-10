package tl.elisensa.inspector;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VisitPhotoRepository extends JpaRepository<VisitPhoto, UUID> {

    List<VisitPhoto> findByVisitIdOrderByTakenAtAsc(UUID visitId);
}
