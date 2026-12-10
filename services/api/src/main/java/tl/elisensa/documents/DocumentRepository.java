package tl.elisensa.documents;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DocumentRepository extends JpaRepository<Document, UUID> {

    /** The documents in force (removed ones are kept for the audit trail but ignored). */
    List<Document> findByApplicationIdAndRemovedOnIsNullOrderByStageAscKindAscUploadedOnAsc(UUID applicationId);

    Optional<Document> findByIdAndApplicationIdAndRemovedOnIsNull(UUID id, UUID applicationId);
}
