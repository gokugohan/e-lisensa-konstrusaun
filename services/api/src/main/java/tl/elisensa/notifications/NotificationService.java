package tl.elisensa.notifications;

import java.time.Clock;
import java.time.Instant;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.UUID;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tl.elisensa.applications.Application;
import tl.elisensa.applications.ApplicationRepository;
import tl.elisensa.applications.CaseNotice;
import tl.elisensa.clock.ClockKind;
import tl.elisensa.clock.LegalClockService;
import tl.elisensa.clock.LegalClockService.RunningClock;
import tl.elisensa.security.Caller;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Deadline alerts at 75%, 90% and overdue for every running legal clock (project rule 2; art. 54 working days), and
 * case notices (e.g. the inspection date, art. 38). Owner's choice (19 Nov 2026): in the app, plus an outbox for SMS /
 * email senders to come. Each notice goes once (dedupe key). Texts are translation keys + parameters: no personal data.
 */
@Service
public class NotificationService {

    public record NotificationView(UUID id, String messageKey, Map<String, String> params, UUID applicationId,
                                   Instant createdAt, boolean read) {}

    static final String ALERT_75 = "notif.deadline75";
    static final String ALERT_90 = "notif.deadline90";
    static final String ALERT_OVERDUE = "notif.overdue";

    private final NotificationRepository notices;
    private final NotificationReadRepository reads;
    private final ApplicationRepository applications;
    private final LegalClockService clocks;
    private final JsonMapper json;
    private final Clock clock;

    public NotificationService(NotificationRepository notices, ApplicationRepository applications, LegalClockService clocks,
                               JsonMapper json, Clock clock, NotificationReadRepository reads) {
        this.reads = reads;
        this.notices = notices;
        this.applications = applications;
        this.clocks = clocks;
        this.json = json;
        this.clock = clock;
    }

    /** Called by the daily sweep: one alert per clock and level, to whoever must act on that clock. */
    @Transactional
    public int sweepDeadlines() {
        int sent = 0;
        for (RunningClock rc : clocks.running()) {
            var s = rc.state();
            if (s.paused()) continue;
            String level = s.overdue() ? ALERT_OVERDUE : s.ratio() >= 0.9 ? ALERT_90 : s.ratio() >= 0.75 ? ALERT_75 : null;
            if (level == null) continue;
            Application a = applications.findById(rc.applicationId()).orElse(null);
            if (a == null) continue;
            Map<String, String> params = new LinkedHashMap<>();
            params.put("ref", a.getReference());
            params.put("kind", s.kind().name());
            params.put("due", s.due().toString());
            for (Recipient r : recipients(a, rc)) {
                if (send(r, a.getId(), level, params, rc.clockId() + ":" + level + ":" + r)) sent++;
            }
        }
        return sent;
    }

    /** Case notices for the holder (e.g. the inspection date). */
    @EventListener
    @Transactional
    public void onCaseNotice(CaseNotice n) {
        Application a = applications.findById(n.applicationId()).orElseThrow();
        Map<String, String> params = new LinkedHashMap<>(n.params());
        params.put("ref", a.getReference());
        String key = n.applicationId() + ":" + n.messageKey() + ":" + String.join(",", n.params().values());
        send(new Recipient(a.getOwnerSubject(), null), a.getId(), n.messageKey(), params, key);
    }

    /**
     * A notice to a person or a role's shared inbox, sent once per {@code dedupe}. For modules without a licence case
     * (enforcement): {@code applicationId} may be null; the link then comes from the parameters (e.g. "caseId").
     */
    @Transactional
    public boolean notify(String subject, String role, UUID applicationId, String key, Map<String, String> params,
                          String dedupe) {
        return send(new Recipient(subject, role), applicationId, key, params, dedupe);
    }

    @Transactional(readOnly = true)
    public List<NotificationView> inbox(Caller caller) {
        List<Notification> list = notices.inbox(caller.subject(), roles(caller));
        Set<UUID> readByMe = new HashSet<>(list.isEmpty() ? List.of()
                : reads.readBy(caller.subject(), list.stream().map(Notification::getId).toList()));
        return list.stream().map(n -> view(n, n.getRecipientSubject() != null ? n.getReadAt() != null : readByMe.contains(n.getId())))
                .toList();
    }

    /** Marks a notice read; only its recipient (or a member of its role) can. Others: not found. */
    @Transactional
    public NotificationView markRead(UUID id, Caller caller) {
        Notification n = notices.findById(id).orElseThrow(() -> new NoSuchElementException("err.notificationNotFound"));
        boolean mine = caller.subject().equals(n.getRecipientSubject())
                || (n.getRecipientRole() != null && roles(caller).contains(n.getRecipientRole()));
        if (!mine) throw new NoSuchElementException("err.notificationNotFound");
        if (n.getRecipientSubject() != null) {
            n.markRead(Instant.now(clock));
        } else if (!reads.existsById(new NotificationRead.Key(n.getId(), caller.subject()))) {
            reads.save(new NotificationRead(n.getId(), caller.subject(), Instant.now(clock))); // read for this person only
        }
        return view(n, true);
    }

    // ---- helpers -------------------------------------------------------------------------------

    /** Who acts on this clock: the holder, MOP technicians (and the Director-General for the licence decision), or the body. */
    private static List<Recipient> recipients(Application a, RunningClock rc) {
        return switch (rc.state().owner()) {
            case APPLICANT -> List.of(new Recipient(a.getOwnerSubject(), null));
            case EXTERNAL_BODY -> List.of(new Recipient(null, Caller.BODY_PREFIX + rc.subject().toLowerCase().replace('_', '-')));
            case ADMINISTRATION -> rc.state().kind() == ClockKind.LICENCE_DECISION
                    ? List.of(new Recipient(null, Caller.TECHNICIAN), new Recipient(null, Caller.DIRECTOR))
                    : List.of(new Recipient(null, Caller.TECHNICIAN));
        };
    }

    private boolean send(Recipient r, UUID applicationId, String key, Map<String, String> params, String dedupe) {
        if (notices.existsByDedupeKey(dedupe)) return false;
        notices.save(new Notification(r.subject(), r.role(), applicationId, key, json.writeValueAsString(params),
                Instant.now(clock), dedupe));
        return true;
    }

    private NotificationView view(Notification n, boolean read) {
        Map<String, String> params = json.readValue(n.getParams(), new TypeReference<Map<String, String>>() {});
        return new NotificationView(n.getId(), n.getMessageKey(), params, n.getApplicationId(), n.getCreatedAt(), read);
    }

    private static Set<String> roles(Caller c) {
        Set<String> roles = new HashSet<>();
        if (c.technician()) roles.add(Caller.TECHNICIAN);
        if (c.director()) roles.add(Caller.DIRECTOR);
        if (c.headOfService()) roles.add(Caller.HEAD_OF_SERVICE);
        c.bodies().forEach(b -> roles.add(Caller.BODY_PREFIX + b.toLowerCase().replace('_', '-')));
        if (roles.isEmpty()) roles.add("-"); // "in ()" is not valid SQL
        return roles;
    }

    private record Recipient(String subject, String role) {
        @Override public String toString() { return subject != null ? "s=" + subject : "r=" + role; }
    }
}
