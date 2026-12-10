package tl.elisensa.help;

import java.nio.charset.StandardCharsets;
import java.util.List;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** The role manuals, public (they describe the procedure of the law, nothing about any case). */
@RestController
public class HelpController {

    private final HelpService help;

    public HelpController(HelpService help) {
        this.help = help;
    }

    @GetMapping("/api/public/help")
    public List<String> roles() { return HelpService.ROLES; }

    @GetMapping(value = "/api/public/help/{role}", produces = "text/markdown;charset=UTF-8")
    public ResponseEntity<String> manual(@PathVariable String role) {
        return ResponseEntity.ok().cacheControl(CacheControl.noCache()).body(help.manual(role));
    }

    @GetMapping("/api/public/help/img/{name}")
    public ResponseEntity<byte[]> image(@PathVariable String name) {
        return ResponseEntity.ok().contentType(MediaType.IMAGE_PNG).header("X-Content-Type-Options", "nosniff")
                .cacheControl(CacheControl.maxAge(java.time.Duration.ofHours(1))).body(help.image(name));
    }

    @GetMapping("/api/public/help/{role}.pdf")
    public ResponseEntity<byte[]> pdf(@PathVariable String role) {
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename("e-Lisensa-manual-" + role + ".pdf", StandardCharsets.UTF_8).build().toString())
                .cacheControl(CacheControl.noCache())
                .body(help.manualPdf(role));
    }
}
