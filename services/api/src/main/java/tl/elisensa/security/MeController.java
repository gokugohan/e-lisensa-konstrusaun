package tl.elisensa.security;

import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Who the browser is logged in as. Display only: the server re-checks every request. */
@RestController
class MeController {

    record Me(String displayName, List<String> roles) {}

    /** 204 when nobody is logged in (a visitor on the public pages), so the browser does not log a failed request. */
    @GetMapping("/api/me")
    ResponseEntity<Me> me(Authentication auth) {
        if (auth == null || !(auth.getPrincipal() instanceof OidcUser user)) {
            return ResponseEntity.noContent().build();
        }
        List<String> roles = auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(a -> a.startsWith("ROLE_"))
                .map(a -> a.substring(5))
                .sorted()
                .toList();
        return ResponseEntity.ok(new Me(user.getFullName(), roles));
    }
}
