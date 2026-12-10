package tl.elisensa.admin;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.time.Duration;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import tl.elisensa.admin.BrandingService.Branding;
import tl.elisensa.security.Caller;

/** General settings (ADR 0031): read by anyone (public header), changed by the system administrator only. */
@RestController
public class BrandingController {

    public record Settings(@Size(max = 60) String appName, @Size(max = 120) String orgLine, @Size(max = 200) String supportEmail,
                           @Size(max = 40) String supportPhone) {}

    private final BrandingService branding;

    public BrandingController(BrandingService branding) {
        this.branding = branding;
    }

    private static String name(Authentication auth) {
        return auth.getPrincipal() instanceof OidcUser u && u.getPreferredUsername() != null ? u.getPreferredUsername() : "admin";
    }

    @GetMapping("/api/public/branding")
    public ResponseEntity<Branding> get() {
        return ResponseEntity.ok().cacheControl(CacheControl.noCache()).body(branding.get());
    }

    /** The custom logo; 404 when the default one (shipped with the web app) is in use. The URL carries the version. */
    @GetMapping("/api/public/branding/logo")
    public ResponseEntity<byte[]> logo() {
        byte[] png = branding.logo();
        if (png == null) return ResponseEntity.notFound().build();
        return ResponseEntity.ok().contentType(MediaType.IMAGE_PNG).header("X-Content-Type-Options", "nosniff")
                .cacheControl(CacheControl.maxAge(Duration.ofDays(30)).cachePublic()).body(png);
    }

    @PutMapping("/api/system/branding")
    public Branding update(@Valid @RequestBody Settings b, Authentication auth) {
        return branding.update(b.appName(), b.orgLine(), b.supportEmail(), b.supportPhone(), Caller.from(auth), name(auth));
    }

    @PostMapping("/api/system/branding/logo")
    public Branding logo(@RequestParam("file") MultipartFile file, Authentication auth) throws IOException {
        return branding.setLogo(file.getBytes(), Caller.from(auth), name(auth));
    }

    @PostMapping("/api/system/branding/logo/reset")
    public Branding reset(Authentication auth) {
        return branding.resetLogo(Caller.from(auth), name(auth));
    }
}
