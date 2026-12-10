package tl.elisensa.admin;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface AdminEventRepository extends JpaRepository<AdminEvent, UUID> {}
