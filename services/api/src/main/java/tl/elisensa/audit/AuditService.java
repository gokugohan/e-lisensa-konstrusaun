package tl.elisensa.audit;

import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuditService {

    private final AuditRepository repo;
    private final Clock clock;

    public AuditService(AuditRepository repo, Clock clock) {
        this.repo = repo;
        this.clock = clock;
    }

    /** Joins the caller's transaction so a rolled-back change leaves no audit record behind. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(UUID applicationId, String actor, String eventKey, String note, String article) {
        repo.save(new AuditEvent(applicationId, clock.instant(), actor, currentSubject(), eventKey, note, article));
    }

    /** The logged-in user of this request, if any. Workflow timers run without one, so they stay null. */
    private static String currentSubject() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getPrincipal() instanceof OidcUser u ? u.getSubject() : null;
    }

    public List<AuditEvent> timeline(UUID applicationId) {
        return repo.findByApplicationIdOrderByAtAscSeqAsc(applicationId);
    }
}
