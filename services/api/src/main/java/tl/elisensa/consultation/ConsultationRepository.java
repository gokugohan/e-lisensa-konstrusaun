package tl.elisensa.consultation;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ConsultationRepository extends JpaRepository<Consultation, UUID> {

    List<Consultation> findByApplicationIdOrderBySentOnAscBodyAsc(UUID applicationId);

    List<Consultation> findByBodyInOrderBySentOnAsc(Collection<ConsultationBody> bodies);

    List<Consultation> findByAnsweredOnIsNull();
}
