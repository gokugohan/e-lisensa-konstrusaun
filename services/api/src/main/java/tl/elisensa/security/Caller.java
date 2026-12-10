package tl.elisensa.security;

import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;

/**
 * Who is calling, as the domain needs it. {@code subject} is the opaque Keycloak id (never a name or ID
 * number: no personal data in logs or URLs). Roles are server-side facts; the browser only displays them.
 * {@code bodies} are the external bodies (art. 15) this user answers for, e.g. "ANLA", "CIVIL_PROTECTION",
 * from the realm roles "body-anla", "body-civil-protection".
 */
public record Caller(String subject, boolean technician, boolean director, Set<String> bodies, boolean legalAdmin,
                     boolean headOfService, boolean systemAdmin) {

    public static final String APPLICANT = "applicant";
    public static final String TECHNICIAN = "mop-technician";
    /** Signs licence decisions (DL 9/2022, art. 20). */
    public static final String DIRECTOR = "director-general";
    public static final String BODY_PREFIX = "body-";
    /** Changes the legal settings (ADR 0016). Not a case role: it gives no access to applications. */
    public static final String LEGAL_ADMIN = "legal-admin";
    /** Confirms stop orders within 7 days (Law 1/2025 art. 5(3), "chefe de serviço"). Owner's choice, 19 Nov 2026. */
    public static final String HEAD_OF_SERVICE = "head-of-service";
    /** Manages users and roles, the holiday calendar, reads the audit log and system status (ADR 0028). No case access. */
    public static final String SYSTEM_ADMIN = "system-admin";

    public Caller {
        Objects.requireNonNull(subject, "subject");
        bodies = Set.copyOf(bodies);
    }

    /** Every caller that is not a system administrator (the shape used before ADR 0028). */
    public Caller(String subject, boolean technician, boolean director, Set<String> bodies, boolean legalAdmin, boolean headOfService) {
        this(subject, technician, director, bodies, legalAdmin, headOfService, false);
    }

    public static Caller systemAdmin(String subject) {
        return new Caller(subject, false, false, Set.of(), false, false, true);
    }

    public static Caller applicant(String subject) {
        return new Caller(subject, false, false, Set.of(), false, false);
    }

    public static Caller technician(String subject) {
        return new Caller(subject, true, false, Set.of(), false, false);
    }

    public static Caller director(String subject) {
        return new Caller(subject, false, true, Set.of(), false, false);
    }

    /** An officer of one or more external bodies; codes as in the consultation module, e.g. "FIRE". */
    public static Caller body(String subject, String... bodyCodes) {
        return new Caller(subject, false, false, Set.of(bodyCodes), false, false);
    }

    public static Caller headOfService(String subject) {
        return new Caller(subject, false, false, Set.of(), false, true);
    }

    public static Caller legalAdmin(String subject) {
        return new Caller(subject, false, false, Set.of(), true, false);
    }

    public static Caller from(Authentication auth) {
        if (auth == null || !(auth.getPrincipal() instanceof OidcUser user)) {
            throw new IllegalStateException("err.notAuthenticated");
        }
        Set<String> roles = auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(a -> a.startsWith("ROLE_"))
                .map(a -> a.substring(5))
                .collect(Collectors.toSet());
        Set<String> bodies = roles.stream()
                .filter(r -> r.startsWith(BODY_PREFIX))
                .map(r -> r.substring(BODY_PREFIX.length()).toUpperCase(Locale.ROOT).replace('-', '_'))
                .collect(Collectors.toSet());
        return new Caller(user.getSubject(), roles.contains(TECHNICIAN), roles.contains(DIRECTOR), bodies,
                roles.contains(LEGAL_ADMIN), roles.contains(HEAD_OF_SERVICE), roles.contains(SYSTEM_ADMIN));
    }

    /** MOP staff may read every application. */
    public boolean staff() {
        return technician || director;
    }

    public boolean isBody() {
        return !bodies.isEmpty();
    }

    /** Role label stored in the audit trail. */
    public String actor() {
        return director ? "director" : headOfService ? "head" : technician ? "officer" : isBody() ? "body"
                : systemAdmin ? "admin" : legalAdmin ? "legal" : "applicant";
    }
}
