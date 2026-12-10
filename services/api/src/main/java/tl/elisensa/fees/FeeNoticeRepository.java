package tl.elisensa.fees;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FeeNoticeRepository extends JpaRepository<FeeNotice, UUID> {}
