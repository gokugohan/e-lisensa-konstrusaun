package tl.elisensa.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tl.elisensa.admin.AdminService;
import tl.elisensa.support.TestFiles;

/**
 * ADR 0034: OWASP checks that need the whole application: SQL injection attempts on every input that reaches SQL,
 * no internal details in errors, security headers, and the public rate limit. Docker required.
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "elisensa.rate-limit.public-per-minute=40")
@Import({TestFiles.class, tl.elisensa.support.Postgres.class})
class SecurityIT {

    @Autowired MockMvc mvc;
    @Autowired AdminService admin;

    static final List<String> PAYLOADS = List.of(
            "' OR '1'='1", "1; DROP TABLE application; --", "LC-2026-0001' UNION SELECT applicant_name FROM application --",
            "%' OR 1=1 --", "\\'; select pg_sleep(5); --", "<script>alert(1)</script>");

    /** No class names, SQL or stack traces ever reach a client. */
    static void noLeak(MvcResult r) throws Exception {
        String body = r.getResponse().getContentAsString();
        assertThat(r.getResponse().getStatus()).as(body).isLessThan(500);
        assertThat(body).doesNotContainIgnoringCase("exception").doesNotContain("org.").doesNotContain("java.")
                .doesNotContainIgnoringCase("select ").doesNotContainIgnoringCase("sql").doesNotContain("<script>");
    }

    @Test
    void owaspA03_sqlInjectionOnPublicInputs_isInert() throws Exception {
        for (String p : PAYLOADS) {
            String enc = URLEncoder.encode(p, StandardCharsets.UTF_8).replace("+", "%20");
            noLeak(mvc.perform(get("/api/public/licences/" + enc)).andReturn());
            noLeak(mvc.perform(get("/api/public/stop-orders/" + enc)).andReturn());
        }
        // the tables are still there and answer normally
        mvc.perform(get("/api/public/stats")).andExpect(status().isOk());
    }

    @Test
    void owaspA03_sqlInjectionInTheAuditSearch_isTreatedAsText() {
        var sam = Caller.systemAdmin("sub-sam");
        for (String p : PAYLOADS) {
            var page = admin.audit(null, null, null, p, 0, 50, sam);
            assertThat(page.rows()).allMatch(r -> (r.reference() + r.eventKey() + r.note() + r.actor()).contains(p.replace("%", "")) || page.total() == 0);
        }
        assertThatThrownBy(() -> admin.audit("CASE' OR '1'='1", null, null, null, 0, 50, sam)).hasMessage("err.badRequest");
    }

    @Test
    void owaspA05_securityHeadersOnEveryApiResponse() throws Exception {
        mvc.perform(get("/api/public/stats"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().string("Referrer-Policy", "strict-origin-when-cross-origin"))
                .andExpect(header().string("Content-Security-Policy", org.hamcrest.Matchers.containsString("frame-ancestors 'none'")))
                .andExpect(header().string("Permissions-Policy", org.hamcrest.Matchers.containsString("camera=()")));
    }

    @Test
    void owaspA05_unknownPathsAndWrongMethods_giveAKeyNotInternals() throws Exception {
        var staff = oidcLogin().authorities(new SimpleGrantedAuthority("ROLE_mop-technician"));
        noLeak(mvc.perform(get("/api/officer/applications/not-a-uuid").with(staff)).andReturn());
        noLeak(mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/public/stats")).andReturn());
    }

    @Test
    void owaspApi4_publicEndpointsAreRateLimited() throws Exception {
        int limited = 0;
        for (int i = 0; i < 60; i++) {
            if (mvc.perform(get("/api/public/help").with(r -> { r.setRemoteAddr("203.0.113.9"); return r; })).andReturn().getResponse().getStatus() == 429) limited++;
        }
        assertThat(limited).isGreaterThanOrEqualTo(20 - 1); // 40 per minute allowed, the rest refused
        MvcResult r = mvc.perform(get("/api/public/help").with(req -> { req.setRemoteAddr("203.0.113.9"); return req; })).andReturn();
        assertThat(r.getResponse().getStatus()).isEqualTo(429);
        assertThat(r.getResponse().getHeader("Retry-After")).isEqualTo("60");
        // another address is not affected
        mvc.perform(get("/api/public/help").with(req -> { req.setRemoteAddr("203.0.113.10"); return req; })).andExpect(status().isOk());
    }
}
