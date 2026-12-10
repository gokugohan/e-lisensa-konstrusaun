package tl.elisensa.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.authority.mapping.GrantedAuthoritiesMapper;
import org.springframework.security.oauth2.core.oidc.user.OidcUserAuthority;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Backend-for-frontend: the API is the OIDC client of Keycloak (authorization code + PKCE) and gives the
 * browser a session cookie. The browser never holds a token. Every rule below is enforced here, never in
 * the SPA (project rule 1). Roles come from the Keycloak realm roles claim "roles" in the ID token.
 */
@Configuration
@EnableWebSecurity
class SecurityConfig {

    @Bean
    SecurityFilterChain api(HttpSecurity http, @Value("${elisensa.web-origin:http://localhost:5173}") String webOrigin,
                            @Value("${elisensa.oidc.issuer}") String issuer,
                            @Value("${spring.security.oauth2.client.registration.keycloak.client-id}") String clientId)
            throws Exception {
        http
            .authorizeHttpRequests(a -> a
                // Error dispatches (e.g. a 400 forwarded to /error) carry the original status and message;
                // denying them turned every API error into a bare 403.
                .dispatcherTypeMatchers(jakarta.servlet.DispatcherType.ERROR).permitAll()
                .requestMatchers("/actuator/health/**").permitAll()
                // Eligibility check is public: citizens learn whether they need a licence before logging in.
                .requestMatchers("/api/eligibility/**").permitAll()
                // Public licence check by number / QR code (R11): initials only, no personal data.
                .requestMatchers("/api/public/**").permitAll()
                // Staff only (DL 9/2022 art. 13: the administration checks completeness).
                // "Who am I": open, so a visitor gets 204 (nobody) instead of a 401 the browser logs as an error on
                // every public page. Reveals nothing: only the caller's own session. Other endpoints still answer 401.
                .requestMatchers("/api/me").permitAll()
                // Legal settings (ADR 0016): anyone signed in reads them; only the legal administrator changes them.
                .requestMatchers("/api/rules/**").authenticated()
                .requestMatchers("/api/notifications/**").authenticated()
                // Enforcement (Law 1/2025): MOP staff only; who may do what is checked in the service.
                .requestMatchers("/api/enforcement/**").hasAnyRole(Caller.TECHNICIAN, Caller.HEAD_OF_SERVICE, Caller.DIRECTOR)
                // Inspector app (ADR 0019): inspectors record; MOP staff read. Checked again in the service.
                .requestMatchers("/api/inspector/**").hasAnyRole(Caller.TECHNICIAN, Caller.HEAD_OF_SERVICE, Caller.DIRECTOR)
                .requestMatchers("/api/admin/**").hasRole(Caller.LEGAL_ADMIN)
                // System administration (ADR 0028): users and roles, holidays, audit log, status. Checked again in the service.
                .requestMatchers("/api/system/**").hasRole(Caller.SYSTEM_ADMIN)
                .requestMatchers("/api/officer/**").hasRole(Caller.TECHNICIAN)
                // Art. 20: the Director-General signs licence decisions.
                .requestMatchers("/api/director/**").hasRole(Caller.DIRECTOR)
                // External bodies (art. 15): only their own consultations; ownership is checked in the service.
                .requestMatchers("/api/body/**").access((auth, ctx) -> new AuthorizationDecision(
                        auth.get().getAuthorities().stream()
                                .anyMatch(g -> g.getAuthority().startsWith("ROLE_" + Caller.BODY_PREFIX))))
                .requestMatchers("/api/**").hasAnyRole(Caller.APPLICANT, Caller.TECHNICIAN, Caller.DIRECTOR)
                .requestMatchers("/oauth2/**", "/login/**").permitAll()
                .anyRequest().denyAll())
            // After login every role passes through /start, which sends it to its own first page (the web app decides).
            .oauth2Login(o -> o.defaultSuccessUrl(webOrigin.replaceAll("/+$", "") + "/start", true))
            // API calls get 401 (the SPA starts the login), never a redirect to Keycloak.
            .exceptionHandling(e -> e.defaultAuthenticationEntryPointFor(
                    new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED),
                    PathPatternRequestMatcher.pathPattern("/api/**")))
            // Logging out must also end the Keycloak session, or the next "Log in" passes straight through without
            // asking for a password. The app session is closed here; the answer tells the browser where to go to end
            // the Keycloak one (RP-initiated logout). The ID token is NOT put in that URL (it carries the name, rule 6).
            .logout(l -> l.logoutUrl("/api/logout").logoutSuccessHandler((request, response, authentication) -> {
                if (authentication != null && authentication.getPrincipal() instanceof org.springframework.security.oauth2.core.oidc.user.OidcUser) {
                    response.setStatus(HttpStatus.OK.value());
                    response.setContentType("application/json");
                    response.setCharacterEncoding("UTF-8");
                    response.getWriter().write("{\"logoutUrl\":\"" + endSessionUrl(issuer, clientId, webOrigin) + "\"}");
                } else {
                    response.setStatus(HttpStatus.NO_CONTENT.value());
                }
            }))
            // SPA double-submit cookie: JS reads XSRF-TOKEN and echoes it in X-XSRF-TOKEN.
            .csrf(c -> c.csrfTokenRepository(CookieCsrfTokenRepository.withHttpOnlyFalse())
                    .csrfTokenRequestHandler(new CsrfTokenRequestAttributeHandler()))
            .addFilterAfter(new CsrfCookieFilter(), CsrfFilter.class)
            // Security headers (ADR 0034, OWASP A05): no MIME sniffing, no framing (clickjacking), HTTPS only once served
            // over HTTPS, no referrer leaking case paths to other sites, no browser features the API never needs.
            // The web app's own Content-Security-Policy is set where it is served (vite preview / reverse proxy).
            .headers(h -> h
                    .contentTypeOptions(Customizer.withDefaults())
                    .frameOptions(f -> f.deny())
                    .httpStrictTransportSecurity(hsts -> hsts.includeSubDomains(true).maxAgeInSeconds(31_536_000))
                    .referrerPolicy(r -> r.policy(org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN))
                    .contentSecurityPolicy(c -> c.policyDirectives("frame-ancestors 'none'; base-uri 'none'; form-action 'self'"))
                    .addHeaderWriter(new org.springframework.security.web.header.writers.StaticHeadersWriter(
                            "Permissions-Policy", "camera=(), microphone=(), geolocation=(), payment=(), usb=()")));
        return http.build();
    }

    /** Keycloak's end-session URL: after it, the browser comes back to the web app's start (a path the client allows). */
    static String endSessionUrl(String issuer, String clientId, String webOrigin) {
        var utf8 = java.nio.charset.StandardCharsets.UTF_8;
        return issuer.replaceAll("/+$", "") + "/protocol/openid-connect/logout?client_id="
                + java.net.URLEncoder.encode(clientId, utf8)
                + "&post_logout_redirect_uri=" + java.net.URLEncoder.encode(webOrigin.replaceAll("/+$", "") + "/", utf8);
    }

    /**
     * The ID token must come from our realm: its issuer is checked (besides the signature from the realm's keys and the
     * standard OIDC checks). The endpoints are written out (no discovery), so the issuer is configured explicitly.
     */
    @Bean
    org.springframework.security.oauth2.jwt.JwtDecoderFactory<org.springframework.security.oauth2.client.registration.ClientRegistration>
            idTokenDecoderFactory(@Value("${elisensa.oidc.issuer}") String issuer) {
        var factory = new org.springframework.security.oauth2.client.oidc.authentication.OidcIdTokenDecoderFactory();
        factory.setJwtValidatorFactory(registration -> idTokenValidator(registration, issuer));
        return factory;
    }

    static org.springframework.security.oauth2.core.OAuth2TokenValidator<org.springframework.security.oauth2.jwt.Jwt> idTokenValidator(
            org.springframework.security.oauth2.client.registration.ClientRegistration registration, String issuer) {
        return new org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator<>(
                new org.springframework.security.oauth2.client.oidc.authentication.OidcIdTokenValidator(registration),
                new org.springframework.security.oauth2.jwt.JwtIssuerValidator(issuer));
    }

    /** Maps the realm roles in the ID token to ROLE_* authorities. */
    @Bean
    GrantedAuthoritiesMapper realmRoles() {
        return authorities -> {
            Set<GrantedAuthority> mapped = new HashSet<>(authorities);
            for (GrantedAuthority a : authorities) {
                if (a instanceof OidcUserAuthority oidc && oidc.getIdToken().getClaim("roles") instanceof Collection<?> roles) {
                    roles.forEach(r -> mapped.add(new SimpleGrantedAuthority("ROLE_" + r)));
                }
            }
            return mapped;
        };
    }

    /** Spring defers creating the CSRF cookie until the token is read; touch it so the SPA always gets one. */
    static final class CsrfCookieFilter extends OncePerRequestFilter {
        @Override
        protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
                throws ServletException, IOException {
            CsrfToken token = (CsrfToken) req.getAttribute(CsrfToken.class.getName());
            if (token != null) token.getToken();
            chain.doFilter(req, res);
        }
    }
}
