package tl.elisensa.licence;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import tl.elisensa.licence.LicenceDocumentService.Pdf;
import tl.elisensa.licence.LicenceDocumentService.PublicLicence;
import tl.elisensa.security.Caller;

/** Licence document and site notice (arts. 26, 27); public check by licence number (R11, initials only). */
@RestController
public class LicenceDocumentController {

    private final LicenceDocumentService service;

    public LicenceDocumentController(LicenceDocumentService service) {
        this.service = service;
    }

    @GetMapping("/api/applications/{id}/licence.pdf")
    public ResponseEntity<byte[]> licence(@PathVariable UUID id, Authentication auth) {
        return pdf(service.licence(id, Caller.from(auth)));
    }

    @GetMapping("/api/applications/{id}/site-notice.pdf")
    public ResponseEntity<byte[]> siteNotice(@PathVariable UUID id, Authentication auth) {
        return pdf(service.siteNotice(id, Caller.from(auth)));
    }

    @GetMapping("/api/applications/{id}/use-licence.pdf")
    public ResponseEntity<byte[]> useLicence(@PathVariable UUID id, Authentication auth) {
        return pdf(service.useLicence(id, Caller.from(auth)));
    }

    /** Public: anyone with the number or the QR code can check that a licence is real and valid. */
    @GetMapping("/api/public/licences/{number}")
    public PublicLicence verify(@PathVariable String number) {
        return service.verify(number);
    }

    private static ResponseEntity<byte[]> pdf(Pdf p) {
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline().filename(p.fileName(), StandardCharsets.UTF_8).build().toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .header("X-Content-Type-Options", "nosniff")
                .header("X-Document-SHA256", p.sha256()) // same value as the public check shows
                .body(p.content());
    }
}
