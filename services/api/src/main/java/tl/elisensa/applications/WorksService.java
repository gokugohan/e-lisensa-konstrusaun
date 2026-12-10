package tl.elisensa.applications;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.runtime.Execution;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tl.elisensa.applications.ApplicationDtos.ApplicationView;
import tl.elisensa.applications.ApplicationDtos.InspectionResult;
import tl.elisensa.applications.ApplicationDtos.InspectionSchedule;
import tl.elisensa.audit.AuditService;
import tl.elisensa.calendar.CalendarService;
import tl.elisensa.clock.ClockKind;
import tl.elisensa.clock.LegalClockService;
import tl.elisensa.security.Caller;

/**
 * Works, final inspection and use licence (DL 9/2022 arts. 25, 28, 30, 38-39, 43). The server enforces who may act
 * and when; status changes still happen only through the licensing workflow (ApplicationService callbacks).
 * Owner's choices (19 Nov 2026): the applicant records start / stop / resume (the paper site logbook is uploaded for
 * the inspection); a lapse under art. 30 is flagged and declared by an MOP technician with reasons, never automatic.
 */
@Service
public class WorksService {

    /** Art. 38: the inspection committee is notified at least 15 days ahead (working days, art. 54). */
    static final int INSPECTION_NOTICE_WORKING_DAYS = 15;
    static final String LAPSE_MESSAGE = "lapseDeclared";
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.ROOT);

    private final ApplicationService applications;
    private final InspectionRepository inspections;
    private final SubmissionDocuments documents;
    private final LegalClockService clocks;
    private final CalendarService calendar;
    private final AuditService audit;
    private final RuntimeService runtime;

    private final WorksExtensionRepository extensions;
    private final org.flowable.engine.ManagementService management;
    private final org.springframework.context.ApplicationEventPublisher events;

    public WorksService(ApplicationService applications, InspectionRepository inspections, SubmissionDocuments documents,
                        LegalClockService clocks, CalendarService calendar, AuditService audit, RuntimeService runtime,
                        WorksExtensionRepository extensions, org.flowable.engine.ManagementService management,
                        org.springframework.context.ApplicationEventPublisher events) {
        this.extensions = extensions;
        this.management = management;
        this.events = events;
        this.applications = applications;
        this.inspections = inspections;
        this.documents = documents;
        this.clocks = clocks;
        this.calendar = calendar;
        this.audit = audit;
        this.runtime = runtime;
    }

    // ---- Holder (applicant) -------------------------------------------------------------------

    /** Art. 30: works started (today). Starts the works period of the licence (art. 25). */
    @Transactional
    public ApplicationView start(UUID id, Caller caller) {
        Application a = applications.owned(id, caller);
        applications.requireNoEmbargo(a); // Law 1/2025 art. 4
        require(a, ApplicationStatus.LICENCE_ISSUED, "err.notStartable");
        applications.completeTask(a, "startWorks", Map.of());
        return applications.view(applications.get(id));
    }

    /** Art. 30: works stopped. More than 30 working days stopped is a ground for lapse. */
    @Transactional
    public ApplicationView stop(UUID id, String reason, Caller caller) {
        Application a = applications.owned(id, caller);
        applications.requireNoEmbargo(a); // Law 1/2025 art. 4
        require(a, ApplicationStatus.WORKS, "err.notInWorks");
        if (a.getWorksStoppedOn() != null) throw new IllegalStateException("err.alreadyStopped");
        a.stopWorks(clocks.today());
        clocks.startSide(id, ClockKind.WORKS_STOPPAGE, ApplicationService.STOPPAGE, clocks.today());
        audit.record(id, caller.actor(), "ev.worksStopped",
                reason == null || reason.isBlank() ? null : reason.strip(), "DL 9/2022, art. 30.º");
        return applications.view(a);
    }

    @Transactional
    public ApplicationView resume(UUID id, Caller caller) {
        Application a = applications.owned(id, caller);
        applications.requireNoEmbargo(a); // Law 1/2025 art. 4
        require(a, ApplicationStatus.WORKS, "err.notInWorks");
        if (a.getWorksStoppedOn() == null) throw new IllegalStateException("err.notStopped");
        a.resumeWorks();
        clocks.stopSide(id, ApplicationService.STOPPAGE);
        audit.record(id, caller.actor(), "ev.worksResumed", null, "DL 9/2022, art. 30.º");
        return applications.view(a);
    }

    /**
     * Art. 38: the holder asks for the final inspection once the works are finished: as-built drawings, the site
     * logbook and the technical director's final declaration must be uploaded first (checklist stage 4).
     */
    @Transactional
    public ApplicationView requestInspection(UUID id, Caller caller) {
        Application a = applications.owned(id, caller);
        applications.requireNoEmbargo(a); // Law 1/2025 art. 4
        require(a, ApplicationStatus.WORKS, "err.notInWorks");
        if (a.getWorksStoppedOn() != null) throw new IllegalStateException("err.worksStopped");
        documents.requireComplete(a, a.getRegime(), 4);
        inspections.save(new Inspection(id, clocks.today()));
        applications.completeTask(a, "requestInspection", Map.of());
        return applications.view(applications.get(id));
    }

    /** Art. 30: the holder asks, once, for more time to finish the works (at most half the works period). */
    @Transactional
    public ApplicationView requestExtension(UUID id, String reason, Caller caller) {
        Application a = applications.owned(id, caller);
        applications.requireNoEmbargo(a); // Law 1/2025 art. 4
        require(a, ApplicationStatus.WORKS, "err.notInWorks");
        if (extensions.existsById(id)) throw new IllegalStateException("err.extensionAlreadyRequested");
        if (reason == null || reason.isBlank()) throw new IllegalArgumentException("err.reasonRequired");
        extensions.save(new WorksExtension(id, reason.strip(), clocks.today(), caller.subject()));
        audit.record(id, caller.actor(), "ev.worksExtensionRequested", reason.strip(), "DL 9/2022, art. 30.º");
        return applications.view(a);
    }

    /**
     * Art. 30: grants (moving the works period and its BPMN timer) or refuses with reasons. At most half the works period;
     * the technician or the Director-General decides, as the case's legal settings say (question 15).
     */
    @Transactional
    public ApplicationView decideExtension(UUID id, boolean grant, Integer months, String note, Caller caller) {
        Application a = applications.get(id);
        boolean allowed = applications.rulesOf(a).worksExtensionGrantedBy() == tl.elisensa.rules.RuleSet.Decider.DIRECTOR
                ? caller.director() : caller.technician();
        if (!allowed) throw new AccessDeniedException("err.forbidden");
        WorksExtension x = extensions.findById(id).orElseThrow(() -> new IllegalStateException("err.noExtensionRequest"));
        if (x.getDecidedOn() != null) throw new IllegalStateException("err.extensionAlreadyDecided");
        String reasons = note == null || note.isBlank() ? null : note.strip();
        if (grant) {
            int max = Math.max(1, applications.worksMonths(a) / 2);
            if (months == null || months < 1 || months > max) throw new IllegalArgumentException("err.worksExtensionLength");
            x.decide(true, months, reasons, caller.subject(), clocks.today());
            if (a.getStatus() == ApplicationStatus.WORKS) {
                clocks.extendCurrent(id, ClockKind.WORKS_PERIOD, months);
                management.createTimerJobQuery().processInstanceId(a.getProcessInstanceId()).list().stream()
                        .filter(j -> "worksPeriodDue".equals(j.getElementId()))
                        .forEach(j -> management.rescheduleTimeDateJob(j.getId(), clocks.dueIso(id)));
            }
            audit.record(id, caller.actor(), "ev.worksExtensionGranted", String.valueOf(months), "DL 9/2022, art. 30.º");
        } else {
            if (reasons == null) throw new IllegalArgumentException("err.reasonRequired");
            x.decide(false, null, reasons, caller.subject(), clocks.today());
            audit.record(id, caller.actor(), "ev.worksExtensionRefused", reasons, "DL 9/2022, art. 30.º");
        }
        events.publishEvent(new CaseNotice(id, grant ? "notif.extensionGranted" : "notif.extensionRefused", Map.of()));
        return applications.view(applications.get(id));
    }

    // ---- MOP technician -----------------------------------------------------------------------

    /** Art. 38: sets the inspection date (at least 15 working days ahead) and who inspects. May be moved before it. */
    @Transactional
    public ApplicationView schedule(UUID id, InspectionSchedule s, Caller caller) {
        requireTechnician(caller);
        Application a = applications.get(id);
        require(a, ApplicationStatus.INSPECTION_REQUESTED, "err.noInspection");
        Inspection i = open(id);
        LocalDate earliest = calendar.addWorkingDays(clocks.today(), INSPECTION_NOTICE_WORKING_DAYS);
        if (s.date().isBefore(earliest)) throw new IllegalArgumentException("err.inspectionTooSoon");
        i.schedule(s.date(), s.committee().strip(), caller.subject());
        audit.record(id, caller.actor(), "ev.inspectionScheduled", DATE.format(s.date()) + " — " + s.committee().strip(),
                "DL 9/2022, art. 38.º");
        // the holder hears the date (owner's choice: in the app + outbox; no names in the notice)
        events.publishEvent(new CaseNotice(id, "notif.inspectionScheduled", Map.of("date", s.date().toString())));
        return applications.view(a);
    }

    /** Art. 39: records the result, on or after the inspection date. Corrections need written reasons. */
    @Transactional
    public ApplicationView record(UUID id, InspectionResult r, Caller caller) {
        requireTechnician(caller);
        Application a = applications.get(id);
        require(a, ApplicationStatus.INSPECTION_REQUESTED, "err.noInspection");
        Inspection i = open(id);
        if (i.getScheduledFor() == null) throw new IllegalStateException("err.inspectionNotScheduled");
        if (clocks.today().isBefore(i.getScheduledFor())) throw new IllegalStateException("err.inspectionNotYet");
        String note = r.note() == null || r.note().isBlank() ? "" : r.note().strip();
        if (r.outcome().equals("CORRECTIONS") && note.isEmpty()) throw new IllegalArgumentException("err.reasonRequired");
        i.decide(r.outcome(), note.isEmpty() ? null : note, clocks.today(), caller.subject());
        applications.completeTask(a, "recordInspection", Map.of("inspectionOutcome", r.outcome(), "officerNote", note));
        return applications.view(applications.get(id));
    }

    /** Art. 43: issues the use licence after an approved inspection. */
    @Transactional
    public ApplicationView issueUseLicence(UUID id, Caller caller) {
        requireTechnician(caller);
        Application a = applications.get(id);
        require(a, ApplicationStatus.INSPECTION_APPROVED, "err.notApprovedForUse");
        applications.completeTask(a, "issueUseLicence", Map.of());
        return applications.view(applications.get(id));
    }

    /** Art. 30: declares the licence lapsed, only when a ground exists, with written reasons. */
    @Transactional
    public ApplicationView declareLapse(UUID id, String note, Caller caller) {
        Application a = applications.get(id);
        // Q12, art. 30: the technician (default) or the Director-General declares, as this case's settings say;
        // with AUTOMATIC nobody does (the daily sweep does it, see lapseAutomatically).
        var by = applications.rulesOf(a).lapseDeclaredBy();
        boolean allowed = by == tl.elisensa.rules.RuleSet.Decider.DIRECTOR ? caller.director()
                : by == tl.elisensa.rules.RuleSet.Decider.TECHNICIAN && caller.technician();
        if (!allowed) throw new AccessDeniedException("err.forbidden");
        if (note == null || note.isBlank()) throw new IllegalArgumentException("err.reasonRequired");
        if (!applications.lapseGround(a)) throw new IllegalStateException("err.noLapseGround");
        Execution x = runtime.createExecutionQuery()
                .processInstanceId(a.getProcessInstanceId())
                .messageEventSubscriptionName(LAPSE_MESSAGE)
                .singleResult();
        if (x == null) throw new IllegalStateException("err.noLapseGround");
        runtime.messageEventReceived(LAPSE_MESSAGE, x.getId(), Map.of("officerNote", note.strip(), "lapseActor", caller.actor()));
        return applications.view(applications.get(id));
    }

    /** Q12 AUTOMATIC, art. 30: lapses the licence when a ground exists and the case's settings say no one decides. */
    @Transactional
    public boolean lapseAutomatically(UUID id) {
        Application a = applications.get(id);
        if (applications.rulesOf(a).lapseDeclaredBy() != tl.elisensa.rules.RuleSet.Decider.AUTOMATIC || !applications.lapseGround(a)) {
            return false;
        }
        Execution x = runtime.createExecutionQuery().processInstanceId(a.getProcessInstanceId())
                .messageEventSubscriptionName(LAPSE_MESSAGE).singleResult();
        if (x == null) return false;
        String why = a.getStatus() == ApplicationStatus.LICENCE_ISSUED ? "START_WORKS" : "WORKS_STOPPAGE";
        runtime.messageEventReceived(LAPSE_MESSAGE, x.getId(), Map.of("officerNote", why, "lapseActor", "system"));
        return true;
    }

    // ---- helpers -------------------------------------------------------------------------------

    private Inspection open(UUID id) {
        return inspections.findFirstByApplicationIdAndResultIsNull(id)
                .orElseThrow(() -> new IllegalStateException("err.noInspection"));
    }

    private static void require(Application a, ApplicationStatus s, String error) {
        if (a.getStatus() != s) throw new IllegalStateException(error);
    }

    private static void requireTechnician(Caller caller) {
        if (!caller.technician()) throw new AccessDeniedException("err.forbidden");
    }
}
