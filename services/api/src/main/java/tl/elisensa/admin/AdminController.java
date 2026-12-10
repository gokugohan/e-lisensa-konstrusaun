package tl.elisensa.admin;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import tl.elisensa.admin.AdminService.AuditPage;
import tl.elisensa.admin.AdminService.Created;
import tl.elisensa.admin.AdminService.HolidayView;
import tl.elisensa.admin.AdminService.Status;
import tl.elisensa.admin.AdminService.UserPage;
import tl.elisensa.admin.AdminService.UserView;
import tl.elisensa.security.Caller;

/** System administration (ADR 0028): /api/system/** is for the system-admin role only (SecurityConfig and service). */
@RestController
public class AdminController {

    public record NewUser(@NotBlank @Size(max = 50) String username, @NotBlank @Size(max = 100) String firstName,
                          @NotBlank @Size(max = 100) String lastName, @Size(max = 200) String email, @NotNull List<String> roles) {}
    public record Roles(@NotNull List<String> roles) {}
    public record Enable(boolean enabled, @Size(max = 500) String reason) {}
    public record NewHoliday(@NotNull LocalDate day, @NotBlank @Size(max = 120) String name, boolean estimated,
                             @NotBlank @Size(max = 500) String reason) {}
    public record Reason(@NotBlank @Size(max = 500) String reason) {}

    private final AdminService admin;

    public AdminController(AdminService admin) {
        this.admin = admin;
    }

    /** The administrator's username, for the trail (the subject stays opaque). */
    private static String name(Authentication auth) {
        return auth.getPrincipal() instanceof OidcUser u && u.getPreferredUsername() != null ? u.getPreferredUsername() : "admin";
    }

    public record UserSearch(@Size(max = 100) String search, int page, int size) {}
    public record AuditSearch(String source, LocalDate from, LocalDate to, @Size(max = 100) String q, int page, int size) {}

    /** POST: a name typed in the search box must not land in URLs or access logs (rule 6). */
    @PostMapping("/api/system/users/search")
    public UserPage users(@Valid @RequestBody UserSearch b, Authentication auth) {
        return admin.users(b.search(), b.page(), b.size() == 0 ? 25 : b.size(), Caller.from(auth));
    }

    @GetMapping("/api/system/roles")
    public List<String> roles() { return AdminService.MANAGED_ROLES; }

    /** The temporary password is in this answer only: never cached, never logged. */
    @PostMapping("/api/system/users")
    public ResponseEntity<Created> create(@Valid @RequestBody NewUser b, Authentication auth) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(admin.create(b.username(), b.firstName(), b.lastName(), b.email(), b.roles(), Caller.from(auth), name(auth)));
    }

    @PutMapping("/api/system/users/{id}/roles")
    public UserView roles(@PathVariable String id, @Valid @RequestBody Roles b, Authentication auth) {
        return admin.setRoles(id, b.roles(), Caller.from(auth), name(auth));
    }

    @PutMapping("/api/system/users/{id}/enabled")
    public UserView enabled(@PathVariable String id, @Valid @RequestBody Enable b, Authentication auth) {
        return admin.setEnabled(id, b.enabled(), b.reason(), Caller.from(auth), name(auth));
    }

    @PostMapping("/api/system/users/{id}/password")
    public ResponseEntity<Created> password(@PathVariable String id, Authentication auth) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(admin.resetPassword(id, Caller.from(auth), name(auth)));
    }

    @GetMapping("/api/system/holidays")
    public List<HolidayView> holidays(Authentication auth) { return admin.holidays(Caller.from(auth)); }

    @PostMapping("/api/system/holidays")
    public HolidayView addHoliday(@Valid @RequestBody NewHoliday b, Authentication auth) {
        return admin.addHoliday(b.day(), b.name(), b.estimated(), b.reason(), Caller.from(auth), name(auth));
    }

    @PostMapping("/api/system/holidays/{day}/confirm")
    public HolidayView confirmHoliday(@PathVariable LocalDate day, @Valid @RequestBody Reason b, Authentication auth) {
        return admin.confirmHoliday(day, b.reason(), Caller.from(auth), name(auth));
    }

    /** POST with a body (not DELETE with a query): the reason stays out of URLs and access logs. */
    @PostMapping("/api/system/holidays/{day}/remove")
    public ResponseEntity<Void> removeHoliday(@PathVariable LocalDate day, @Valid @RequestBody Reason b, Authentication auth) {
        admin.removeHoliday(day, b.reason(), Caller.from(auth), name(auth));
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/api/system/audit/search")
    public AuditPage audit(@Valid @RequestBody AuditSearch b, Authentication auth) {
        return admin.audit(b.source(), b.from(), b.to(), b.q(), b.page(), b.size() == 0 ? 50 : b.size(), Caller.from(auth));
    }

    @GetMapping("/api/system/status")
    public Status status(Authentication auth) { return admin.status(Caller.from(auth)); }
}
