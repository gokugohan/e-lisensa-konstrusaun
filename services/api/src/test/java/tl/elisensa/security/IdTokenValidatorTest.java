package tl.elisensa.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.jwt.Jwt;

/** The ID token must come from our realm (issuer check), besides the standard OIDC checks. */
class IdTokenValidatorTest {

    static final String ISSUER = "http://localhost:8180/realms/elisensa";
    static final ClientRegistration KEYCLOAK = ClientRegistration.withRegistrationId("keycloak")
            .clientId("elisensa-web").clientSecret("x").authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
            .redirectUri("{baseUrl}/login/oauth2/code/{registrationId}").scope("openid")
            .authorizationUri(ISSUER + "/protocol/openid-connect/auth").tokenUri(ISSUER + "/protocol/openid-connect/token")
            .jwkSetUri(ISSUER + "/protocol/openid-connect/certs").build();

    private static Jwt token(String issuer) {
        Instant now = Instant.now();
        return Jwt.withTokenValue("t").header("alg", "RS256").issuer(issuer).subject("sub-ana").audience(java.util.List.of("elisensa-web"))
                .claim("azp", "elisensa-web").issuedAt(now).expiresAt(now.plusSeconds(300)).build();
    }

    @Test
    void aTokenFromOurRealmIsAccepted() {
        assertThat(SecurityConfig.idTokenValidator(KEYCLOAK, ISSUER).validate(token(ISSUER)).hasErrors()).isFalse();
    }

    @Test
    void aTokenFromAnotherIssuerIsRefused() {
        assertThat(SecurityConfig.idTokenValidator(KEYCLOAK, ISSUER).validate(token("http://evil.example/realms/elisensa")).hasErrors())
                .isTrue();
    }

    @Test
    void logoutAlsoEndsTheKeycloakSession_withoutPuttingTheIdTokenInTheUrl() {
        String url = SecurityConfig.endSessionUrl(ISSUER + "/", "elisensa-web", "http://localhost:5173/");
        assertThat(url).isEqualTo(ISSUER + "/protocol/openid-connect/logout?client_id=elisensa-web"
                + "&post_logout_redirect_uri=http%3A%2F%2Flocalhost%3A5173%2F");
        assertThat(url).doesNotContain("id_token_hint"); // the token carries the name (rule 6)
    }
}
