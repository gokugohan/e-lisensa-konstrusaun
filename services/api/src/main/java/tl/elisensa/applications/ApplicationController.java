package tl.elisensa.applications;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tl.elisensa.applications.ApplicationDtos.ApplicationView;
import tl.elisensa.applications.ApplicationDtos.CompletenessDecision;
import tl.elisensa.applications.ApplicationDtos.CreateApplication;
import tl.elisensa.applications.ApplicationDtos.PreliminaryDecision;
import tl.elisensa.applications.ApplicationDtos.QueueItem;
import tl.elisensa.security.Caller;

/**
 * Access rules live in SecurityConfig (roles) and ApplicationService (ownership). The caller always comes
 * from the server-side session, never from the request body.
 */
@RestController
public class ApplicationController {

    private final ApplicationService service;

    public ApplicationController(ApplicationService service) {
        this.service = service;
    }

    @PostMapping("/api/applications")
    @ResponseStatus(HttpStatus.CREATED)
    public ApplicationView create(@Valid @RequestBody CreateApplication body, Authentication auth) {
        return service.createDraft(body, Caller.from(auth));
    }

    /** The caller's own applications, newest first. */
    @GetMapping("/api/applications")
    public List<QueueItem> mine(Authentication auth) {
        return service.mine(Caller.from(auth));
    }

    /** Submits the draft. The facts stored with the draft are used; a body, if sent, is ignored. */
    @PostMapping("/api/applications/{id}/submit")
    public ApplicationView submit(@PathVariable UUID id, Authentication auth) {
        return service.submit(id, null, Caller.from(auth));
    }

    @PostMapping("/api/applications/{id}/corrections")
    public ApplicationView corrections(@PathVariable UUID id, Authentication auth) {
        return service.submitCorrections(id, Caller.from(auth));
    }

    @GetMapping("/api/applications/{id}")
    public ApplicationView get(@PathVariable UUID id, Authentication auth) {
        return service.find(id, Caller.from(auth));
    }

    @GetMapping("/api/officer/queue")
    public List<QueueItem> queue(Authentication auth) {
        return service.queue(Caller.from(auth));
    }

    @PostMapping("/api/officer/applications/{id}/preliminary-decision")
    public ApplicationView preliminary(@PathVariable UUID id, @Valid @RequestBody PreliminaryDecision body,
                                       Authentication auth) {
        return service.decidePreliminary(id, body, Caller.from(auth));
    }

    @PostMapping("/api/officer/applications/{id}/completeness")
    public ApplicationView completeness(@PathVariable UUID id, @Valid @RequestBody CompletenessDecision body,
                                      Authentication auth) {
        return service.decideCompleteness(id, body, Caller.from(auth));
    }
}
