package tl.elisensa.inspector;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import tl.elisensa.inspector.InspectorService.AgendaItem;
import tl.elisensa.inspector.InspectorService.PhotoView;
import tl.elisensa.inspector.InspectorService.VisitRequest;
import tl.elisensa.inspector.InspectorService.VisitView;
import tl.elisensa.security.Caller;

/** Inspector app API (ADR 0019). PUT with the phone's ids: syncing twice stores once. */
@RestController
public class InspectorController {

    private final InspectorService service;

    public InspectorController(InspectorService service) {
        this.service = service;
    }

    @GetMapping("/api/inspector/agenda")
    public List<AgendaItem> agenda(Authentication auth) { return service.agenda(Caller.from(auth)); }

    @GetMapping("/api/inspector/checklist")
    public List<String> checklist() { return service.checklist(); }

    @PutMapping("/api/inspector/visits/{id}")
    public VisitView visit(@PathVariable UUID id, @RequestBody VisitRequest body, Authentication auth) {
        return service.saveVisit(id, body, Caller.from(auth));
    }

    @PutMapping("/api/inspector/visits/{visitId}/photos/{photoId}")
    public PhotoView photo(@PathVariable UUID visitId, @PathVariable UUID photoId, @RequestParam("file") MultipartFile file,
                           @RequestParam(value = "takenAt", required = false) Instant takenAt,
                           @RequestParam(value = "latitude", required = false) BigDecimal latitude,
                           @RequestParam(value = "longitude", required = false) BigDecimal longitude,
                           Authentication auth) throws IOException {
        return service.savePhoto(visitId, photoId, file.getBytes(), takenAt, latitude, longitude, Caller.from(auth));
    }

    @GetMapping("/api/inspector/visits")
    public List<VisitView> visits(@RequestParam(required = false) UUID applicationId,
                                  @RequestParam(required = false) UUID enforcementCaseId, Authentication auth) {
        Caller caller = Caller.from(auth);
        if (applicationId != null) return service.forApplication(applicationId, caller);
        if (enforcementCaseId != null) return service.forEnforcementCase(enforcementCaseId, caller);
        throw new IllegalArgumentException("err.visit.target");
    }

    @GetMapping("/api/inspector/photos/{photoId}")
    public ResponseEntity<byte[]> photo(@PathVariable UUID photoId, Authentication auth) {
        var p = service.photo(photoId, Caller.from(auth));
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(p.contentType()))
                .header(HttpHeaders.CACHE_CONTROL, "private, max-age=3600")
                .header("X-Content-Type-Options", "nosniff")
                .body(p.content());
    }
}
