package tl.elisensa.licence;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface IssuedDocumentRepository extends JpaRepository<IssuedDocument, UUID> {

    Optional<IssuedDocument> findByApplicationIdAndKind(UUID applicationId, LicenceDocumentService.Kind kind);
}
