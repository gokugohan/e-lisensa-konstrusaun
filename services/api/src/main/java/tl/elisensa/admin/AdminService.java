package tl.elisensa.admin;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.TreeSet;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.info.BuildProperties;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tl.elisensa.calendar.Holiday;
import tl.elisensa.calendar.HolidayRepository;
import tl.elisensa.documents.DocumentStore;
import tl.elisensa.documents.VirusScanner;
import tl.elisensa.security.Caller;

/**
 * System administration (ADR 0028), for the system-admin role only (also checked in SecurityConfig):
 * users and roles (through the identity directory, every change in admin_event), the holiday calendar that drives the
 * working-day deadlines (DL 9/2022 art. 54), one audit log over every trail, and the system status.
 * No access to the content of cases.
 */
@Service
public class AdminService {

    /** The realm roles e-Lisensa manages. Anything else in Keycloak (its own admin roles) is never touched. */
    public static final List<String> MANAGED_ROLES = List.of(Caller.APPLICANT, Caller.TECHNICIAN, Caller.HEAD_OF_SERVICE,
            Caller.DIRECTOR, Caller.LEGAL_ADMIN, Caller.SYSTEM_ADMIN, "body-anla", "body-fire", "body-edtl", "body-btl",
            "body-civil-protection");
    static final ZoneId DILI = ZoneId.of("Asia/Dili");

    public record UserView(String id, String username, String firstName, String lastName, String email, boolean enabled,
                           Instant createdAt, List<String> roles) {}
    public record UserPage(int total, List<UserView> users) {}
    /** The one time the temporary password is shown: to the administrator, to hand over (it is never stored). */
    public record Created(UserView user, String temporaryPassword) {}
    public record HolidayView(LocalDate day, String name, boolean estimated, boolean editable) {}
    public record AuditRow(String source, Instant at, String actor, String eventKey, String note, String article, String reference) {}
    public record AuditPage(int total, List<AuditRow> rows) {}
    public record Check(String name, boolean ok) {}
    public record Status(String version, Instant serverTime, List<Check> checks, Long outboxPending, Long failedJobs,
                         Long applications, Long enforcementCases) {}

    private final IdentityDirectory directory;
    private final AdminEventRepository events;
    private final HolidayRepository holidays;
    private final NamedParameterJdbcTemplate jdbc;
    private final DocumentStore store;
    private final VirusScanner scanner;
    private final ObjectProvider<BuildProperties> build;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    AdminService(IdentityDirectory directory, AdminEventRepository events, HolidayRepository holidays,
                 NamedParameterJdbcTemplate jdbc, DocumentStore store, VirusScanner scanner,
                 ObjectProvider<BuildProperties> build, Clock clock) {
        this.directory = directory;
        this.events = events;
        this.holidays = holidays;
        this.jdbc = jdbc;
        this.store = store;
        this.scanner = scanner;
        this.build = build;
        this.clock = clock;
    }

    private static void require(Caller caller) {
        if (!caller.systemAdmin()) throw new AccessDeniedException("err.forbidden");
    }

    private void trail(Caller caller, String actorName, String action, String target, String detail) {
        events.save(new AdminEvent(Instant.now(clock), caller.subject(), actorName, action, target, detail));
    }

    // ---- Users and roles -------------------------------------------------------------------------------------

    public UserPage users(String search, int page, int size, Caller caller) {
        require(caller);
        int max = Math.min(Math.max(size, 1), 100);
        var p = directory.users(search, Math.max(page, 0) * max, max);
        return new UserPage(p.total(), p.users().stream().map(AdminService::view).toList());
    }

    public Created create(String username, String firstName, String lastName, String email, List<String> roles,
                          Caller caller, String actorName) {
        require(caller);
        String u = username == null ? "" : username.strip().toLowerCase(java.util.Locale.ROOT);
        if (!u.matches("[a-z0-9][a-z0-9._-]{2,49}")) throw new IllegalArgumentException("err.admin.username");
        if (blank(firstName) || blank(lastName)) throw new IllegalArgumentException("err.admin.name");
        String mail = blank(email) ? null : email.strip();
        if (mail != null && !mail.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) throw new IllegalArgumentException("err.admin.email");
        Set<String> wanted = managed(roles);
        if (wanted.isEmpty()) throw new IllegalArgumentException("err.admin.noRole");
        String password = temporaryPassword();
        String id = directory.create(new IdentityDirectory.NewUser(u, firstName.strip(), lastName.strip(), mail), password);
        directory.setRoles(id, wanted, Set.copyOf(MANAGED_ROLES));
        trail(caller, actorName, "USER_CREATED", u, String.join(", ", wanted)); // codes only: the screen shows them in words
        return new Created(view(directory.user(id)), password);
    }

    public UserView setRoles(String id, List<String> roles, Caller caller, String actorName) {
        require(caller);
        Set<String> wanted = managed(roles);
        // never lock yourself out of administration
        if (id.equals(caller.subject()) && !wanted.contains(Caller.SYSTEM_ADMIN)) throw new IllegalArgumentException("err.admin.self");
        var before = directory.user(id);
        directory.setRoles(id, wanted, Set.copyOf(MANAGED_ROLES));
        var after = directory.user(id);
        trail(caller, actorName, "ROLES_CHANGED", before.username(), managedOf(before.roles()) + " -> " + managedOf(after.roles()));
        return view(after);
    }

    public UserView setEnabled(String id, boolean enabled, String reason, Caller caller, String actorName) {
        require(caller);
        if (id.equals(caller.subject()) && !enabled) throw new IllegalArgumentException("err.admin.self");
        if (!enabled && blank(reason)) throw new IllegalArgumentException("err.reasonRequired");
        var u = directory.user(id);
        directory.setEnabled(id, enabled);
        trail(caller, actorName, enabled ? "USER_ENABLED" : "USER_DISABLED", u.username(), blank(reason) ? null : reason.strip());
        return view(directory.user(id));
    }

    public Created resetPassword(String id, Caller caller, String actorName) {
        require(caller);
        var u = directory.user(id);
        String password = temporaryPassword();
        directory.resetPassword(id, password);
        trail(caller, actorName, "PASSWORD_RESET", u.username(), null);
        return new Created(view(u), password);
    }

    private static Set<String> managed(List<String> roles) {
        Set<String> out = new LinkedHashSet<>();
        for (String r : roles == null ? List.<String>of() : roles) {
            if (!MANAGED_ROLES.contains(r)) throw new IllegalArgumentException("err.admin.role");
            out.add(r);
        }
        return out;
    }

    private static String managedOf(Set<String> roles) {
        return String.join(", ", new TreeSet<>(roles.stream().filter(MANAGED_ROLES::contains).toList()));
    }

    private static UserView view(IdentityDirectory.User u) {
        return new UserView(u.id(), u.username(), u.firstName(), u.lastName(), u.email(), u.enabled(), u.createdAt(),
                MANAGED_ROLES.stream().filter(u.roles()::contains).toList());
    }

    /** 16 characters from an alphabet without look-alikes (0/O, 1/l/I), with upper, lower and digits. */
    String temporaryPassword() {
        String upper = "ABCDEFGHJKLMNPQRSTUVWXYZ", lower = "abcdefghijkmnopqrstuvwxyz", digits = "23456789";
        String all = upper + lower + digits;
        char[] p = new char[16];
        p[0] = upper.charAt(random.nextInt(upper.length()));
        p[1] = lower.charAt(random.nextInt(lower.length()));
        p[2] = digits.charAt(random.nextInt(digits.length()));
        for (int i = 3; i < p.length; i++) p[i] = all.charAt(random.nextInt(all.length()));
        for (int i = p.length - 1; i > 0; i--) { int j = random.nextInt(i + 1); char c = p[i]; p[i] = p[j]; p[j] = c; }
        return new String(p);
    }

    // ---- Holiday calendar (DL 9/2022 art. 54) ------------------------------------------------------------------

    private LocalDate today() {
        return LocalDate.now(clock.withZone(DILI));
    }

    @Transactional(readOnly = true)
    public List<HolidayView> holidays(Caller caller) {
        require(caller);
        LocalDate today = today();
        return holidays.findAll().stream().sorted(java.util.Comparator.comparing(Holiday::getDay))
                .map(h -> new HolidayView(h.getDay(), h.getName(), h.isEstimated(), !h.getDay().isBefore(today))).toList();
    }

    /**
     * Adds a holiday. Only today or later: a past date would silently move deadlines that already ran out
     * (the history of a case must not change after the fact).
     */
    @Transactional
    public HolidayView addHoliday(LocalDate day, String name, boolean estimated, String reason, Caller caller, String actorName) {
        require(caller);
        if (day == null || day.isBefore(today())) throw new IllegalArgumentException("err.admin.pastHoliday");
        if (blank(name)) throw new IllegalArgumentException("err.admin.holidayName");
        if (blank(reason)) throw new IllegalArgumentException("err.reasonRequired");
        if (holidays.existsById(day)) throw new IllegalArgumentException("err.admin.holidayExists");
        holidays.save(new Holiday(day, name.strip(), estimated));
        trail(caller, actorName, estimated ? "HOLIDAY_ADDED_ESTIMATED" : "HOLIDAY_ADDED", day.toString(), name.strip() + " · " + reason.strip());
        return new HolidayView(day, name.strip(), estimated, true);
    }

    @Transactional
    public void removeHoliday(LocalDate day, String reason, Caller caller, String actorName) {
        require(caller);
        Holiday h = holidays.findById(day).orElseThrow(() -> new NoSuchElementException("err.admin.holidayNotFound"));
        if (day.isBefore(today())) throw new IllegalArgumentException("err.admin.pastHoliday");
        if (blank(reason)) throw new IllegalArgumentException("err.reasonRequired");
        holidays.delete(h);
        trail(caller, actorName, "HOLIDAY_REMOVED", day.toString(), h.getName() + " · " + reason.strip());
    }

    /** The government announced an estimated date (e.g. a religious holiday): it is now official. */
    @Transactional
    public HolidayView confirmHoliday(LocalDate day, String reason, Caller caller, String actorName) {
        require(caller);
        Holiday h = holidays.findById(day).orElseThrow(() -> new NoSuchElementException("err.admin.holidayNotFound"));
        if (blank(reason)) throw new IllegalArgumentException("err.reasonRequired");
        h.confirm();
        trail(caller, actorName, "HOLIDAY_CONFIRMED", day.toString(), h.getName() + " · " + reason.strip());
        return new HolidayView(h.getDay(), h.getName(), false, !day.isBefore(today()));
    }

    // ---- Audit log --------------------------------------------------------------------------------------------

    /** Every trail in one place, newest first: licensing cases, enforcement, legal settings and administration. */
    @Transactional(readOnly = true)
    public AuditPage audit(String source, LocalDate from, LocalDate to, String text, int page, int size, Caller caller) {
        require(caller);
        String union = """
                select 'CASE' as source, a.at, a.actor, a.event_key, a.note, a.article, ap.reference as ref
                  from audit_event a join application ap on ap.id = a.application_id
                union all
                select 'ENFORCEMENT', e.at, e.actor, e.event_key, e.note, e.article, c.reference
                  from enforcement_event e join enforcement_case c on c.id = e.case_id
                union all
                select 'SETTINGS', r.changed_at, 'legal', 'rules.ev.changed', r.note, null, 'v' || r.version from rule_set r
                union all
                select 'ADMIN', m.at, m.actor_name, 'admin.ev.' || m.action, m.detail, null, m.target from admin_event m
                """;
        var where = new ArrayList<String>();
        var p = new MapSqlParameterSource();
        if (source != null && !source.isBlank()) {
            if (!Set.of("CASE", "ENFORCEMENT", "SETTINGS", "ADMIN").contains(source)) throw new IllegalArgumentException("err.badRequest");
            where.add("source = :source");
            p.addValue("source", source);
        }
        if (from != null) { where.add("at >= :from"); p.addValue("from", java.sql.Timestamp.from(from.atStartOfDay(DILI).toInstant())); }
        if (to != null) { where.add("at < :to"); p.addValue("to", java.sql.Timestamp.from(to.plusDays(1).atStartOfDay(DILI).toInstant())); }
        if (text != null && !text.isBlank()) {
            where.add("(ref ilike :q or event_key ilike :q or note ilike :q or actor ilike :q)");
            p.addValue("q", "%" + text.strip().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%");
        }
        String filter = where.isEmpty() ? "" : " where " + String.join(" and ", where);
        int max = Math.min(Math.max(size, 1), 1000);
        p.addValue("limit", max).addValue("offset", Math.max(page, 0) * max);
        Integer total = jdbc.queryForObject("select count(*) from (" + union + ") x" + filter, p, Integer.class);
        List<AuditRow> rows = jdbc.query("select * from (" + union + ") x" + filter + " order by at desc limit :limit offset :offset", p,
                (rs, i) -> new AuditRow(rs.getString("source"), rs.getTimestamp("at").toInstant(), rs.getString("actor"),
                        rs.getString("event_key"), rs.getString("note"), rs.getString("article"), rs.getString("ref")));
        return new AuditPage(total == null ? 0 : total, rows);
    }

    // ---- System status ----------------------------------------------------------------------------------------

    public Status status(Caller caller) {
        require(caller);
        List<Check> checks = new ArrayList<>();
        checks.add(new Check("database", count("select 1") != null));
        checks.add(new Check("files", store.healthy()));
        checks.add(new Check("antivirus", scanner.healthy()));
        checks.add(new Check("identity", directory.healthy()));
        BuildProperties b = build.getIfAvailable();
        String version = b != null ? b.getVersion()
                : java.util.Objects.requireNonNullElse(AdminService.class.getPackage().getImplementationVersion(), "dev");
        return new Status(version, Instant.now(clock), checks,
                count("select count(*) from notification where external_status = 'PENDING'"),
                count("select count(*) from act_ru_deadletter_job"),
                count("select count(*) from application where status <> 'DRAFT'"),
                count("select count(*) from enforcement_case"));
    }

    private Long count(String sql) {
        try {
            return jdbc.getJdbcTemplate().queryForObject(sql, Long.class);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }

}
