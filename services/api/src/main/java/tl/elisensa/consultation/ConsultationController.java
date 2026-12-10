package tl.elisensa.consultation;

import jakarta.validation.Valid;
import java.util.EnumSet;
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
import tl.elisensa.consultation.ConsultationDtos.BodyConsultationView;
import tl.elisensa.consultation.ConsultationDtos.ConsultationView;
import tl.elisensa.consultation.ConsultationDtos.GiveOpinion;
import tl.elisensa.consultation.ConsultationDtos.SendConsultations;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.ResponseEntity;
import tl.elisensa.documents.DocumentController;
import tl.elisensa.documents.DocumentService;
import tl.elisensa.documents.DocumentService.DocumentView;
import tl.elisensa.security.Caller;

/** Roles are checked in SecurityConfig; ownership and legal rules in {@link ConsultationService}. */
@RestController
public class ConsultationController {

    private final ConsultationService service;
    private final DocumentService documents;

    public ConsultationController(ConsultationService service, DocumentService documents) {
        this.service = service;
        this.documents = documents;
    }

    /** The technical documents of the consulted application (never identity or ownership papers). */
    @GetMapping("/api/body/consultations/{id}/documents")
    public List<DocumentView> documents(@PathVariable UUID id, Authentication auth) {
        return documents.listSharedWithBodies(service.applicationOfMine(id, Caller.from(auth)));
    }

    @GetMapping("/api/body/consultations/{id}/documents/{documentId}/content")
    public ResponseEntity<InputStreamResource> document(@PathVariable UUID id, @PathVariable UUID documentId,
                                                        Authentication auth) {
        return DocumentController.send(
                documents.downloadSharedWithBodies(service.applicationOfMine(id, Caller.from(auth)), documentId));
    }

    @PostMapping("/api/officer/applications/{id}/consultations")
    @ResponseStatus(HttpStatus.CREATED)
    public List<ConsultationView> send(@PathVariable UUID id, @Valid @RequestBody SendConsultations body,
                                       Authentication auth) {
        return service.send(id, EnumSet.copyOf(body.bodies()), Caller.from(auth));
    }

    @GetMapping("/api/officer/applications/{id}/consultations")
    public List<ConsultationView> list(@PathVariable UUID id, Authentication auth) {
        return service.forApplication(id, Caller.from(auth));
    }

    /** The applicant sees the opinions on their own case (not who answered). */
    @GetMapping("/api/applications/{id}/opinions")
    public List<ConsultationView> opinions(@PathVariable UUID id, Authentication auth) {
        return service.forApplicant(id, Caller.from(auth));
    }

    @GetMapping("/api/body/consultations")
    public List<BodyConsultationView> mine(Authentication auth) {
        return service.forBody(Caller.from(auth));
    }

    @GetMapping("/api/body/consultations/{id}")
    public BodyConsultationView one(@PathVariable UUID id, Authentication auth) {
        return service.getForBody(id, Caller.from(auth));
    }

    @PostMapping("/api/body/consultations/{id}/opinion")
    public BodyConsultationView opinion(@PathVariable UUID id, @Valid @RequestBody GiveOpinion body,
                                        Authentication auth) {
        return service.answer(id, body.result(), body.note(), Caller.from(auth));
    }
}
