package tl.elisensa.applications;

import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import tl.elisensa.applications.ApplicationDtos.ApplicationView;
import tl.elisensa.applications.ApplicationDtos.InspectionResult;
import tl.elisensa.applications.ApplicationDtos.InspectionSchedule;
import tl.elisensa.applications.ApplicationDtos.LapseDeclaration;
import tl.elisensa.applications.ApplicationDtos.WorksStop;
import tl.elisensa.security.Caller;

/** Works (arts. 25, 28, 30), final inspection (arts. 38-39) and use licence (art. 43). */
@RestController
public class WorksController {

    private final WorksService service;

    public WorksController(WorksService service) {
        this.service = service;
    }

    @PostMapping("/api/applications/{id}/works/start")
    public ApplicationView start(@PathVariable UUID id, Authentication auth) {
        return service.start(id, Caller.from(auth));
    }

    @PostMapping("/api/applications/{id}/works/stop")
    public ApplicationView stop(@PathVariable UUID id, @Valid @RequestBody(required = false) WorksStop body,
                                Authentication auth) {
        return service.stop(id, body == null ? null : body.reason(), Caller.from(auth));
    }

    @PostMapping("/api/applications/{id}/works/resume")
    public ApplicationView resume(@PathVariable UUID id, Authentication auth) {
        return service.resume(id, Caller.from(auth));
    }

    /** Art. 30: the holder's one request for more time to finish the works. */
    @PostMapping("/api/applications/{id}/works/extension")
    public ApplicationView requestExtension(@PathVariable UUID id,
                                            @Valid @RequestBody ApplicationDtos.ExtensionRequest body, Authentication auth) {
        return service.requestExtension(id, body.reason(), Caller.from(auth));
    }

    @PostMapping("/api/officer/applications/{id}/works/extension")
    public ApplicationView decideExtension(@PathVariable UUID id,
                                           @Valid @RequestBody ApplicationDtos.ExtensionDecision body, Authentication auth) {
        return service.decideExtension(id, body.grant(), body.months(), body.note(), Caller.from(auth));
    }

    /** Question 15: when the legal settings give the works extension to the Director-General. */
    @PostMapping("/api/director/applications/{id}/works/extension")
    public ApplicationView decideExtensionAsDirector(@PathVariable UUID id,
                                                     @Valid @RequestBody ApplicationDtos.ExtensionDecision body,
                                                     Authentication auth) {
        return service.decideExtension(id, body.grant(), body.months(), body.note(), Caller.from(auth));
    }

    @PostMapping("/api/applications/{id}/inspection-request")
    public ApplicationView requestInspection(@PathVariable UUID id, Authentication auth) {
        return service.requestInspection(id, Caller.from(auth));
    }

    @PostMapping("/api/officer/applications/{id}/inspection/schedule")
    public ApplicationView schedule(@PathVariable UUID id, @Valid @RequestBody InspectionSchedule body, Authentication auth) {
        return service.schedule(id, body, Caller.from(auth));
    }

    @PostMapping("/api/officer/applications/{id}/inspection/result")
    public ApplicationView result(@PathVariable UUID id, @Valid @RequestBody InspectionResult body, Authentication auth) {
        return service.record(id, body, Caller.from(auth));
    }

    @PostMapping("/api/officer/applications/{id}/use-licence")
    public ApplicationView useLicence(@PathVariable UUID id, Authentication auth) {
        return service.issueUseLicence(id, Caller.from(auth));
    }

    @PostMapping("/api/officer/applications/{id}/lapse")
    public ApplicationView lapse(@PathVariable UUID id, @Valid @RequestBody LapseDeclaration body, Authentication auth) {
        return service.declareLapse(id, body.note(), Caller.from(auth));
    }

    /** Q12: when the legal settings give the lapse declaration to the Director-General (art. 30). */
    @PostMapping("/api/director/applications/{id}/lapse")
    public ApplicationView lapseAsDirector(@PathVariable UUID id, @Valid @RequestBody LapseDeclaration body,
                                           Authentication auth) {
        return service.declareLapse(id, body.note(), Caller.from(auth));
    }
}
