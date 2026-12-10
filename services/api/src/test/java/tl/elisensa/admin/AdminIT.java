package tl.elisensa.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import tl.elisensa.calendar.CalendarService;
import tl.elisensa.security.Caller;
import tl.elisensa.support.MovableClock;
import tl.elisensa.support.TestFiles;

/** ADR 0028: system administration. Keycloak is replaced by an in-memory directory. Docker required. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestFiles.class, AdminIT.Beans.class, tl.elisensa.support.Postgres.class})
class AdminIT {

    /** A directory in memory, with the same contract as Keycloak's. */
    static class FakeDirectory implements IdentityDirectory {
        final Map<String, User> users = new LinkedHashMap<>();
        final Map<String, String> passwords = new java.util.HashMap<>();

        @Override public Page users(String search, int first, int max) {
            var list = users.values().stream().filter(u -> search == null || u.username().contains(search)).toList();
            return new Page(list.size(), list.stream().skip(first).limit(max).toList());
        }
        @Override public User user(String id) {
            User u = users.get(id);
            if (u == null) throw new NoSuchElementException("err.userNotFound");
            return u;
        }
        @Override public String create(NewUser n, String temporaryPassword) {
            if (users.values().stream().anyMatch(u -> u.username().equals(n.username()))) throw new IllegalArgumentException("err.userExists");
            String id = UUID.randomUUID().toString();
            users.put(id, new User(id, n.username(), n.firstName(), n.lastName(), n.email(), true, Instant.now(), Set.of()));
            passwords.put(id, temporaryPassword);
            return id;
        }
        @Override public void setRoles(String id, Set<String> roles, Set<String> managed) {
            User u = user(id);
            Set<String> next = new HashSet<>(u.roles());
            next.removeAll(managed);
            next.addAll(roles);
            users.put(id, new User(id, u.username(), u.firstName(), u.lastName(), u.email(), u.enabled(), u.createdAt(), next));
        }
        @Override public void setEnabled(String id, boolean enabled) {
            User u = user(id);
            users.put(id, new User(id, u.username(), u.firstName(), u.lastName(), u.email(), enabled, u.createdAt(), u.roles()));
        }
        @Override public void resetPassword(String id, String temporaryPassword) { user(id); passwords.put(id, temporaryPassword); }
        @Override public boolean healthy() { return true; }
    }

    @TestConfiguration
    static class Beans {
        @Bean @Primary MovableClock testClock() { return new MovableClock(); }
        @Bean @Primary FakeDirectory directory() { return new FakeDirectory(); }
    }

    static final String SAM_ID = "11111111-1111-1111-1111-111111111111";
    static final Caller SAM = Caller.systemAdmin(SAM_ID);
    static final Caller TINA = Caller.technician("sub-tina");

    @Autowired AdminService admin;
    @Autowired FakeDirectory directory;
    @Autowired CalendarService calendar;
    @Autowired MovableClock clock;
    @Autowired MockMvc mvc;
    @Autowired BrandingService branding;

    @BeforeEach
    void reset() {
        clock.setDate("2026-11-20");
        directory.users.clear();
        directory.users.put(SAM_ID, new IdentityDirectory.User(SAM_ID, "sam.admin", "Sam", "Admin", null, true, Instant.now(),
                Set.of(Caller.SYSTEM_ADMIN)));
    }

    @Test
    void adr0028_onlyTheSystemAdministratorReachesAdministration() throws Exception {
        assertThatThrownBy(() -> admin.users("", 0, 25, TINA)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> admin.status(Caller.legalAdmin("sub-lena"))).isInstanceOf(AccessDeniedException.class);
        mvc.perform(get("/api/system/status").with(oidcLogin().authorities(new SimpleGrantedAuthority("ROLE_mop-technician"))))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/system/status").with(oidcLogin().authorities(new SimpleGrantedAuthority("ROLE_system-admin"))))
                .andExpect(status().isOk());
    }

    @Test
    void adr0028_aNewUserGetsOnlyManagedRoles_andAOneTimePassword_andTheChangeIsAudited() {
        assertThatThrownBy(() -> admin.create("X", "A", "B", null, List.of(Caller.TECHNICIAN), SAM, "sam.admin"))
                .hasMessage("err.admin.username");
        assertThatThrownBy(() -> admin.create("maria.soares", "Maria", "Soares", null, List.of("realm-admin"), SAM, "sam.admin"))
                .hasMessage("err.admin.role"); // Keycloak's own admin roles are never handed out
        assertThatThrownBy(() -> admin.create("maria.soares", "Maria", "Soares", "not-an-email", List.of(Caller.TECHNICIAN), SAM, "sam.admin"))
                .hasMessage("err.admin.email");
        var created = admin.create("Maria.Soares", "Maria", "Soares", "maria@mop.gov.tl", List.of(Caller.TECHNICIAN), SAM, "sam.admin");
        assertThat(created.user().username()).isEqualTo("maria.soares");
        assertThat(created.user().roles()).containsExactly(Caller.TECHNICIAN);
        assertThat(created.temporaryPassword()).hasSize(16).matches(".*[A-Z].*").matches(".*[a-z].*").matches(".*[2-9].*");
        assertThat(directory.passwords.get(created.user().id())).isEqualTo(created.temporaryPassword());

        var page = admin.audit("ADMIN", null, null, "maria.soares", 0, 50, SAM);
        assertThat(page.rows()).extracting("eventKey").containsExactly("admin.ev.USER_CREATED");
        assertThat(page.rows().get(0).actor()).isEqualTo("sam.admin");
        assertThat(page.rows().get(0).note()).doesNotContain(created.temporaryPassword()); // never in the trail
    }

    @Test
    void adr0028_anAdministratorCannotLockThemselvesOut_andDisablingNeedsAReason() {
        assertThatThrownBy(() -> admin.setRoles(SAM_ID, List.of(Caller.TECHNICIAN), SAM, "sam.admin")).hasMessage("err.admin.self");
        assertThatThrownBy(() -> admin.setEnabled(SAM_ID, false, "x", SAM, "sam.admin")).hasMessage("err.admin.self");
        String id = admin.create("tomas.lay", "Tomas", "Lay", null, List.of(Caller.APPLICANT), SAM, "sam.admin").user().id();
        assertThatThrownBy(() -> admin.setEnabled(id, false, " ", SAM, "sam.admin")).hasMessage("err.reasonRequired");
        assertThat(admin.setEnabled(id, false, "Left the company", SAM, "sam.admin").enabled()).isFalse();
        assertThat(admin.setRoles(id, List.of(Caller.APPLICANT, Caller.HEAD_OF_SERVICE), SAM, "sam.admin").roles())
                .containsExactly(Caller.APPLICANT, Caller.HEAD_OF_SERVICE);
        var reset = admin.resetPassword(id, SAM, "sam.admin");
        assertThat(directory.passwords.get(id)).isEqualTo(reset.temporaryPassword());
        assertThat(admin.audit("ADMIN", null, null, "tomas.lay", 0, 50, SAM).rows()).extracting("eventKey")
                .contains("admin.ev.USER_DISABLED", "admin.ev.ROLES_CHANGED", "admin.ev.PASSWORD_RESET");
    }

    @Test
    void art54_aNewHolidayMovesWorkingDayDeadlines_butPastDatesCannotChange() {
        LocalDate monday = LocalDate.of(2027, 3, 15);
        assertThat(calendar.addWorkingDays(LocalDate.of(2027, 3, 12), 1)).isEqualTo(monday);
        assertThatThrownBy(() -> admin.addHoliday(LocalDate.of(2026, 11, 19), "Past", false, "x", SAM, "sam.admin"))
                .hasMessage("err.admin.pastHoliday");
        assertThatThrownBy(() -> admin.addHoliday(monday, "Special day", false, " ", SAM, "sam.admin")).hasMessage("err.reasonRequired");
        admin.addHoliday(monday, "Special day", true, "Government resolution 12/2027", SAM, "sam.admin");
        clock.advance(java.time.Duration.ofMinutes(1)); // the trail is ordered by time
        assertThat(calendar.addWorkingDays(LocalDate.of(2027, 3, 12), 1)).isEqualTo(LocalDate.of(2027, 3, 16));
        assertThatThrownBy(() -> admin.addHoliday(monday, "Again", false, "x", SAM, "sam.admin")).hasMessage("err.admin.holidayExists");
        assertThat(admin.confirmHoliday(monday, "Announced in the Jornal da República", SAM, "sam.admin").estimated()).isFalse();
        clock.advance(java.time.Duration.ofMinutes(1));
        admin.removeHoliday(monday, "Resolution revoked", SAM, "sam.admin");
        assertThat(calendar.addWorkingDays(LocalDate.of(2027, 3, 12), 1)).isEqualTo(monday);
        assertThat(admin.holidays(SAM)).filteredOn(h -> h.day().isBefore(LocalDate.of(2026, 11, 20)))
                .allMatch(h -> !h.editable());
        assertThat(admin.audit("ADMIN", null, null, "2027-03-15", 0, 50, SAM).rows()).extracting("eventKey")
                .containsExactly("admin.ev.HOLIDAY_REMOVED", "admin.ev.HOLIDAY_CONFIRMED", "admin.ev.HOLIDAY_ADDED_ESTIMATED");
    }

    @Test
    void adr0028_systemStatusReportsEachDependency() {
        var s = admin.status(SAM);
        assertThat(s.checks()).extracting("name").containsExactly("database", "files", "antivirus", "identity");
        assertThat(s.checks().get(0).ok()).isTrue();
        assertThat(s.outboxPending()).isNotNull();
        assertThat(s.applications()).isNotNull();
    }

    @Test
    void adr0031_generalSettings_onlyTheAdministratorChangesThem_andTheLogoIsReencoded() throws Exception {
        assertThatThrownBy(() -> branding.update("X", null, null, null, TINA, "tina")).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> branding.update(" ", null, null, null, SAM, "sam.admin")).hasMessage("err.admin.appName");
        assertThatThrownBy(() -> branding.update("e-Lisensa", null, "nope", null, SAM, "sam.admin")).hasMessage("err.admin.email");
        var b = branding.update("e-Lisensa MOP", "Ministério das Obras Públicas", "apoio@mop.gov.tl", "+670 333 0000", SAM, "sam.admin");
        assertThat(b.appName()).isEqualTo("e-Lisensa MOP");
        assertThat(b.customLogo()).isFalse();
        mvc.perform(get("/api/public/branding")).andExpect(status().isOk()); // anyone reads them
        mvc.perform(get("/api/public/branding/logo")).andExpect(status().isNotFound()); // default logo in use

        // a big JPEG with metadata comes back as a PNG of at most 512 px
        var img = new java.awt.image.BufferedImage(1200, 600, java.awt.image.BufferedImage.TYPE_INT_RGB);
        var jpg = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(img, "jpg", jpg);
        assertThatThrownBy(() -> branding.setLogo("<svg onload=alert(1)>".getBytes(), SAM, "sam.admin")).hasMessage("err.admin.logoType");
        b = branding.setLogo(jpg.toByteArray(), SAM, "sam.admin");
        assertThat(b.customLogo()).isTrue();
        var stored = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(branding.logo()));
        assertThat(stored.getWidth()).isEqualTo(512);
        assertThat(stored.getHeight()).isEqualTo(256);
        assertThat(branding.logo()).startsWith((byte) 0x89, (byte) 'P', (byte) 'N', (byte) 'G');
        mvc.perform(get("/api/public/branding/logo")).andExpect(status().isOk());

        int version = b.logoVersion();
        b = branding.resetLogo(SAM, "sam.admin");
        assertThat(b.customLogo()).isFalse();
        assertThat(b.logoVersion()).isGreaterThan(version); // the web app reloads the image
        assertThat(admin.audit("ADMIN", null, null, "branding", 0, 50, SAM).rows()).extracting("eventKey")
                .contains("admin.ev.SETTINGS_CHANGED", "admin.ev.LOGO_CHANGED", "admin.ev.LOGO_RESET");
        branding.update("e-Lisensa", null, null, null, SAM, "sam.admin"); // leave the defaults for the other tests
    }
}
