package tl.elisensa.applications;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import tl.elisensa.applications.ApplicationDtos.ApplicationView;
import tl.elisensa.applications.ApplicationDtos.ExtensionDecision;
import tl.elisensa.applications.ApplicationDtos.ExtensionRequest;
import tl.elisensa.applications.ApplicationDtos.LicenceDecision;
import tl.elisensa.applications.ApplicationDtos.QueueItem;
import tl.elisensa.security.Caller;

/**
 * Second stage of the licence (DL 9/2022, arts. 16-22). Roles are checked in SecurityConfig by path;
 * ownership and legal rules in {@link LicenceStageService}.
 */
@RestController
public class LicenceStageController {

    private final LicenceStageService service;

    public LicenceStageController(LicenceStageService service) {
        this.service = service;
    }

    // Applicant
    @PostMapping("/api/applications/{id}/technical-designs")
    public ApplicationView technicalDesigns(@PathVariable UUID id, Authentication auth) {
        return service.submitTechnicalDesigns(id, Caller.from(auth));
    }

    @PostMapping("/api/applications/{id}/extension")
    public ApplicationView requestExtension(@PathVariable UUID id, @Valid @RequestBody ExtensionRequest body,
                                            Authentication auth) {
        return service.requestExtension(id, body.reason(), Caller.from(auth));
    }

    // MOP technician
    @PostMapping("/api/officer/applications/{id}/extension")
    public ApplicationView decideExtension(@PathVariable UUID id, @Valid @RequestBody ExtensionDecision body,
                                           Authentication auth) {
        return service.decideExtension(id, body, Caller.from(auth));
    }

    /** Q5: when the legal settings give the extension to the Director-General (art. 16(1)). */
    @PostMapping("/api/director/applications/{id}/extension")
    public ApplicationView decideExtensionAsDirector(@PathVariable UUID id, @Valid @RequestBody ExtensionDecision body,
                                           Authentication auth) {
        return service.decideExtension(id, body, Caller.from(auth));
    }

    @PostMapping("/api/officer/applications/{id}/licence-proposal")
    public ApplicationView propose(@PathVariable UUID id, @Valid @RequestBody LicenceDecision body, Authentication auth) {
        return service.proposeLicence(id, body, Caller.from(auth));
    }

    @PostMapping("/api/officer/applications/{id}/issue")
    public ApplicationView issue(@PathVariable UUID id, Authentication auth) {
        return service.issueLicence(id, Caller.from(auth));
    }

    // Director-General (art. 20)
    @GetMapping("/api/director/queue")
    public List<QueueItem> directorQueue(Authentication auth) {
        return service.directorQueue(Caller.from(auth));
    }

    @PostMapping("/api/director/applications/{id}/licence-decision")
    public ApplicationView decide(@PathVariable UUID id, @Valid @RequestBody LicenceDecision body, Authentication auth) {
        return service.decideLicence(id, body, Caller.from(auth));
    }
}
