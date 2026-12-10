package tl.elisensa.admin;

import java.net.URI;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tl.elisensa.shared.ServiceUnavailableException;

/**
 * Keycloak's admin REST API, called with the API's own service account (client credentials, client
 * "elisensa-admin-api"). That account holds only realm-management view-users / query-users / manage-users / view-realm,
 * and e-Lisensa only ever touches the realm roles it manages (AdminService.MANAGED_ROLES). Passwords pass through,
 * never stored or logged.
 */
@Component
class KeycloakDirectory implements IdentityDirectory {

    private static final ParameterizedTypeReference<List<Map<String, Object>>> LIST = new ParameterizedTypeReference<>() {};
    private static final ParameterizedTypeReference<Map<String, Object>> MAP = new ParameterizedTypeReference<>() {};

    private final RestClient http;
    private final String tokenUrl;
    private final String adminUrl;
    private final String clientId;
    private final String clientSecret;
    private volatile String token;
    private volatile Instant tokenUntil = Instant.EPOCH;

    KeycloakDirectory(@Value("${elisensa.keycloak.url}") String baseUrl, @Value("${elisensa.keycloak.realm}") String realm,
                      @Value("${elisensa.keycloak.admin-client-id}") String clientId,
                      @Value("${elisensa.keycloak.admin-client-secret}") String clientSecret) {
        String base = baseUrl.replaceAll("/+$", "");
        this.http = RestClient.create();
        this.tokenUrl = base + "/realms/" + realm + "/protocol/openid-connect/token";
        this.adminUrl = base + "/admin/realms/" + realm;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
    }

    private String bearer() {
        if (token != null && Instant.now().isBefore(tokenUntil)) return token;
        var form = new LinkedMultiValueMap<String, String>();
        form.add("grant_type", "client_credentials");
        form.add("client_id", clientId);
        form.add("client_secret", clientSecret);
        try {
            Map<String, Object> r = http.post().uri(tokenUrl).contentType(MediaType.APPLICATION_FORM_URLENCODED).body(form).retrieve().body(MAP);
            token = String.valueOf(r.get("access_token"));
            long seconds = ((Number) r.getOrDefault("expires_in", 60)).longValue();
            tokenUntil = Instant.now().plusSeconds(Math.max(10, seconds - 30));
            return token;
        } catch (RestClientException e) {
            throw new ServiceUnavailableException("err.directoryUnavailable", e);
        }
    }

    private <T> T call(java.util.function.Function<RestClient, T> f) {
        try {
            return f.apply(http);
        } catch (HttpClientErrorException.NotFound e) {
            throw new NoSuchElementException("err.userNotFound");
        } catch (HttpClientErrorException.Conflict e) {
            throw new IllegalArgumentException("err.userExists");
        } catch (RestClientException e) {
            throw new ServiceUnavailableException("err.directoryUnavailable", e);
        }
    }

    @Override
    public Page users(String search, int first, int max) {
        String q = search == null ? "" : search.strip();
        List<Map<String, Object>> rows = call(h -> h.get()
                .uri(adminUrl + "/users?briefRepresentation=false&first={f}&max={m}&search={s}", first, max, q)
                .header("Authorization", "Bearer " + bearer()).retrieve().body(LIST));
        Integer total = call(h -> h.get().uri(adminUrl + "/users/count?search={s}", q)
                .header("Authorization", "Bearer " + bearer()).retrieve().body(Integer.class));
        List<User> users = new ArrayList<>();
        for (Map<String, Object> r : rows) users.add(toUser(r, roles(String.valueOf(r.get("id")))));
        return new Page(total == null ? users.size() : total, users);
    }

    @Override
    public User user(String id) {
        Map<String, Object> r = call(h -> h.get().uri(adminUrl + "/users/{id}", id)
                .header("Authorization", "Bearer " + bearer()).retrieve().body(MAP));
        return toUser(r, roles(id));
    }

    private Set<String> roles(String id) {
        List<Map<String, Object>> r = call(h -> h.get().uri(adminUrl + "/users/{id}/role-mappings/realm", id)
                .header("Authorization", "Bearer " + bearer()).retrieve().body(LIST));
        return r.stream().map(m -> String.valueOf(m.get("name"))).collect(Collectors.toCollection(HashSet::new));
    }

    private static User toUser(Map<String, Object> r, Set<String> roles) {
        Object created = r.get("createdTimestamp");
        return new User(String.valueOf(r.get("id")), (String) r.get("username"), (String) r.get("firstName"),
                (String) r.get("lastName"), (String) r.get("email"), Boolean.TRUE.equals(r.get("enabled")),
                created instanceof Number n ? Instant.ofEpochMilli(n.longValue()) : null, roles);
    }

    @Override
    public String create(NewUser u, String temporaryPassword) {
        Map<String, Object> body = new java.util.HashMap<>();
        body.put("username", u.username());
        body.put("firstName", u.firstName());
        body.put("lastName", u.lastName());
        if (u.email() != null) body.put("email", u.email());
        body.put("enabled", true);
        body.put("credentials", List.of(Map.of("type", "password", "value", temporaryPassword, "temporary", true)));
        URI location = call(h -> h.post().uri(adminUrl + "/users").header("Authorization", "Bearer " + bearer())
                .contentType(MediaType.APPLICATION_JSON).body(body).retrieve().toBodilessEntity().getHeaders().getLocation());
        if (location == null) throw new ServiceUnavailableException("err.directoryUnavailable", null);
        String path = location.getPath();
        return path.substring(path.lastIndexOf('/') + 1);
    }

    @Override
    public void setRoles(String id, Set<String> wanted, Set<String> managed) {
        Set<String> current = roles(id);
        List<Map<String, Object>> add = new ArrayList<>();
        List<Map<String, Object>> remove = new ArrayList<>();
        for (String role : managed) {
            if (wanted.contains(role) && !current.contains(role)) add.add(role(role));
            if (!wanted.contains(role) && current.contains(role)) remove.add(role(role));
        }
        if (!add.isEmpty()) call(h -> h.post().uri(adminUrl + "/users/{id}/role-mappings/realm", id)
                .header("Authorization", "Bearer " + bearer()).contentType(MediaType.APPLICATION_JSON).body(add).retrieve().toBodilessEntity());
        if (!remove.isEmpty()) call(h -> h.method(org.springframework.http.HttpMethod.DELETE).uri(adminUrl + "/users/{id}/role-mappings/realm", id)
                .header("Authorization", "Bearer " + bearer()).contentType(MediaType.APPLICATION_JSON).body(remove).retrieve().toBodilessEntity());
    }

    private Map<String, Object> role(String name) {
        return call(h -> h.get().uri(adminUrl + "/roles/{name}", name)
                .header("Authorization", "Bearer " + bearer()).retrieve().body(MAP));
    }

    @Override
    public void setEnabled(String id, boolean enabled) {
        call(h -> h.put().uri(adminUrl + "/users/{id}", id).header("Authorization", "Bearer " + bearer())
                .contentType(MediaType.APPLICATION_JSON).body(Map.of("enabled", enabled)).retrieve().toBodilessEntity());
        if (!enabled) { // a disabled account must not keep working through an open session
            call(h -> h.post().uri(adminUrl + "/users/{id}/logout", id).header("Authorization", "Bearer " + bearer())
                    .retrieve().toBodilessEntity());
        }
    }

    @Override
    public void resetPassword(String id, String temporaryPassword) {
        call(h -> h.put().uri(adminUrl + "/users/{id}/reset-password", id).header("Authorization", "Bearer " + bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("type", "password", "value", temporaryPassword, "temporary", true)).retrieve().toBodilessEntity());
    }

    @Override
    public boolean healthy() {
        try {
            token = null;
            bearer();
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }
}
