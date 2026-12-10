package tl.elisensa.documents;

import java.io.IOException;
import java.util.List;
import java.util.UUID;
import org.springframework.context.annotation.Configuration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import tl.elisensa.documents.DocumentService.Download;
import tl.elisensa.documents.DocumentService.DocumentView;
import tl.elisensa.security.Caller;

/**
 * Upload, list and download. Files are streamed through the API (no pre-signed storage links), so every
 * download passes the same access check as the case.
 */
@RestController
public class DocumentController {

    private final DocumentService service;

    private final FileProperties.DocumentKinds kinds;
    private final ChecklistService checklists;
    private final tl.elisensa.applications.ApplicationService applications;

    public DocumentController(DocumentService service, FileProperties.DocumentKinds kinds, ChecklistService checklists,
                              tl.elisensa.applications.ApplicationService applications) {
        this.service = service;
        this.kinds = kinds;
        this.checklists = checklists;
        this.applications = applications;
    }

    /** Required documents of this application and whether each is in (DMN document-checklist, R8). */
    @GetMapping("/api/applications/{id}/checklist")
    public List<ChecklistService.Item> checklist(@PathVariable UUID id, Authentication auth) {
        var a = applications.requireReadable(id, Caller.from(auth));
        return checklists.checklist(a, applications.regimeOf(a));
    }

    public record KindView(String kind, int stage) {}

    /** The configured document types and their stage (ADR 0008), so the browser holds no copy of the list. */
    @GetMapping("/api/document-kinds")
    public List<KindView> kinds() {
        return kinds.kinds().entrySet().stream().map(e -> new KindView(e.getKey(), e.getValue())).toList();
    }

    @PostMapping(path = "/api/applications/{id}/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public DocumentView upload(@PathVariable UUID id, @RequestParam("kind") String kind,
                               @RequestParam("file") MultipartFile file, Authentication auth) throws IOException {
        return service.upload(id, kind, file.getOriginalFilename(), file.getBytes(), Caller.from(auth));
    }

    /** Removes a wrong upload while its stage is open (upload again to replace it). */
    @org.springframework.web.bind.annotation.DeleteMapping("/api/applications/{id}/documents/{documentId}")
    @org.springframework.web.bind.annotation.ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT)
    public void remove(@PathVariable UUID id, @PathVariable UUID documentId, Authentication auth) {
        service.remove(id, documentId, Caller.from(auth));
    }

    @GetMapping("/api/applications/{id}/documents")
    public List<DocumentView> list(@PathVariable UUID id, Authentication auth) {
        return service.list(id, Caller.from(auth));
    }

    @GetMapping("/api/applications/{id}/documents/{documentId}/content")
    public ResponseEntity<InputStreamResource> content(@PathVariable UUID id, @PathVariable UUID documentId,
                                                       Authentication auth) {
        return send(service.download(id, documentId, Caller.from(auth)));
    }

    /** Streams a stored file with safe headers. */
    public static ResponseEntity<InputStreamResource> send(Download d) {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(d.contentType()))
                .contentLength(d.sizeBytes())
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(d.fileName(), java.nio.charset.StandardCharsets.UTF_8)
                                .build().toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .header("X-Content-Type-Options", "nosniff")
                .body(new InputStreamResource(d.content()));
    }

    @Configuration
    @EnableConfigurationProperties({FileProperties.class, FileProperties.DocumentKinds.class})
    static class Config {}
}
