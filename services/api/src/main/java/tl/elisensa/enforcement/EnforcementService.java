package tl.elisensa.enforcement;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.flowable.cmmn.api.CmmnManagementService;
import org.flowable.cmmn.api.CmmnRuntimeService;
import org.flowable.cmmn.api.CmmnTaskService;
import org.flowable.task.api.Task;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tl.elisensa.applications.Application;
import tl.elisensa.applications.ApplicationRepository;
import tl.elisensa.applications.ApplicationService;
import tl.elisensa.applications.CaseNotice;
import tl.elisensa.calendar.CalendarService;
import tl.elisensa.enforcement.EnforcementCase.Measure;
import tl.elisensa.enforcement.EnforcementCase.Status;
import tl.elisensa.notifications.NotificationService;
import tl.elisensa.rules.RuleSet.EnforcementDecider;
import tl.elisensa.rules.RulesService;
import tl.elisensa.security.Caller;

/**
 * Enforcement (Law 1/2025) and fines (DL 9/2022 art. 46). The CMMN case (cases/enforcement.cmmn) holds the steps and
 * the 7-working-day lapse timer; this service enforces who may act, when, and with what reasons (project rule 1).
 * Owner's choices (19 Nov 2026): the head of service confirms; the measure is decided by whoever legal setting 17
 * names; the offender learns through a notice PDF and a public status page (no names).
 */
@Service
public class EnforcementService {

    /** Art. 5(3): the stop order lapses unless the head of service confirms it within 7 days (working days, art. 54). */
    static final int CONFIRM_WORKING_DAYS = 7;
    /** Art. 7: the decision on the measure within 3 months of the confirmation. */
    static final int DECISION_MONTHS = 3;
    static final String CASE_KEY = "enforcement";
    private static final String LAW = "Lei 1/2025, art. ";

    public record EventView(Instant at, String actor, String eventKey, String note, String article) {}
    public record FineView(UUID id, Offence offence, boolean company, BigDecimal minUsd, BigDecimal maxUsd,
                           BigDecimal amountUsd, String offenderName, String reasons, LocalDate issuedOn,
                           Fine.Status status, LocalDate paidOn, String paymentReference) {}
    public record CaseView(UUID id, String reference, String parcelCadastralId, String location, Offence finding,
                           String description, String applicationReference, Status status, LocalDate stopOrderOn,
                           LocalDate confirmDueOn, LocalDate confirmedOn, LocalDate decisionDueOn, Measure decision,
                           String decisionNote, LocalDate decisionDeadline, LocalDate decidedOn,
                           String legalisationReference, LocalDate closedOn, String closedNote,
                           EnforcementDecider decidedBy, List<FineView> fines, List<EventView> timeline,
                           String notConfirmedNote, List<MeasureView> measures, Instant foundAt, String witnesses,
                           String worksState, List<NotificationView> notifications, List<AppealView> appeals) {}
    /** Staff only: the names are personal data (rule 6). */
    public record NotificationView(UUID id, EnforcementNotification.Party party, String recipient, LocalDate notifiedOn,
                                   EnforcementNotification.How how) {}
    public record AppealView(UUID id, EnforcementAppeal.Kind kind, String against, LocalDate filedOn, String note,
                             EnforcementAppeal.Outcome outcome, LocalDate decidedOn, String decisionNote) {}
    public record MeasureView(UUID id, EnforcementMeasure.Kind kind, LocalDate orderedOn, LocalDate effectiveOn, LocalDate dueOn,
                              String reasons, String options, BigDecimal costsUsd, LocalDate costsDueOn) {}
    /** Public: what is in force on the site, with dates (no reasons, no names). */
    public record PublicMeasure(EnforcementMeasure.Kind kind, LocalDate effectiveOn, LocalDate dueOn) {}
    /** What anyone may see (QR on the notice): no names, no description. */
    public record PublicView(String reference, Status status, String parcelCadastralId, Offence finding,
                             LocalDate stopOrderOn, LocalDate confirmedOn, Measure decision, LocalDate decisionDeadline,
                             List<PublicMeasure> measures) {}

    private final EnforcementCaseRepository cases;
    private final EnforcementEventRepository events;
    private final FineRepository fines;
    private final ApplicationRepository applications;
    private final CalendarService calendar;
    private final RulesService rules;
    private final NotificationService notifications;
    private final CmmnRuntimeService cmmn;
    private final CmmnTaskService cmmnTasks;
    private final CmmnManagementService cmmnManagement;
    private final ApplicationEventPublisher publisher;
    private final Clock clock;
    private final ApplicationService licensing;
    private final EnforcementMeasureRepository measures;
    private final EnforcementNotificationRepository notices;
    private final EnforcementAppealRepository appeals;

    public EnforcementService(EnforcementCaseRepository cases, EnforcementEventRepository events, FineRepository fines,
                              ApplicationRepository applications, CalendarService calendar, RulesService rules,
                              NotificationService notifications, CmmnRuntimeService cmmn, CmmnTaskService cmmnTasks,
                              CmmnManagementService cmmnManagement, ApplicationEventPublisher publisher, Clock clock,
                              ApplicationService licensing, EnforcementMeasureRepository measures,
                              EnforcementNotificationRepository notices, EnforcementAppealRepository appeals) {
        this.notices = notices;
        this.appeals = appeals;
        this.licensing = licensing;
        this.measures = measures;
        this.cases = cases;
        this.events = events;
        this.fines = fines;
        this.applications = applications;
        this.calendar = calendar;
        this.rules = rules;
        this.notifications = notifications;
        this.cmmn = cmmn;
        this.cmmnTasks = cmmnTasks;
        this.cmmnManagement = cmmnManagement;
        this.publisher = publisher;
        this.clock = clock;
    }

    private LocalDate today() {
        return LocalDate.now(clock);
    }

    /** Law 1/2025's day counts: working days or calendar days, as legal setting 16 says (the law says "dias"). */
    private LocalDate plusDays(LocalDate from, int days) {
        return rules.current().enforcementWorkingDays() ? calendar.addWorkingDays(from, days) : from.plusDays(days);
    }

    // ---- Inspector (MOP technician) ----------------------------------------------------------------------

    /** Art. 4: the inspector records the finding and orders the works to stop (embargo). */
    @Transactional
    public CaseView open(String parcel, String location, Offence finding, String description, String licenceReference,
                         Caller caller) {
        requireTechnician(caller);
        UUID applicationId = null;
        if (licenceReference != null && !licenceReference.isBlank()) {
            applicationId = applications.findByReference(licenceReference.strip())
                    .orElseThrow(() -> new IllegalArgumentException("err.applicationNotFound")).getId();
        }
        LocalDate today = today();
        LocalDate confirmDue = plusDays(today, CONFIRM_WORKING_DAYS);
        String reference = "EMB-%d-%04d".formatted(today.getYear(), cases.nextReference());
        EnforcementCase c = cases.save(new EnforcementCase(reference, parcel.strip().toUpperCase(), location.strip(), finding,
                description.strip(), applicationId, today, caller.subject(), confirmDue));
        var instance = cmmn.createCaseInstanceBuilder().caseDefinitionKey(CASE_KEY).businessKey(reference)
                .variables(Map.of("caseId", c.getId().toString(), "confirmDue", confirmDue.atTime(8, 0).toString(),
                        "confirmed", false)) // set by the confirmation (art. 5(4)) or the refusal (art. 5(5))
                .start();
        c.linkCase(instance.getId());
        record(c, caller, "enf.ev.stopOrdered", finding.name(), LAW + "4.º");
        notifications.notify(null, Caller.HEAD_OF_SERVICE, null, "notif.stopOrderToConfirm",
                Map.of("ref", reference, "caseId", c.getId().toString(), "due", confirmDue.toString()),
                c.getId() + ":toConfirm");
        if (applicationId != null) { // the licence holder hears it too, and the licensed works are stopped (art. 4)
            publisher.publishEvent(new CaseNotice(applicationId, "notif.stopOrder", Map.of("emb", reference)));
            licensing.applyEmbargo(applicationId, reference);
        }
        return view(c);
    }

    // ---- Head of service ------------------------------------------------------------------------------

    /** Art. 5(3): confirms the stop order within 7 working days; the decision is then due within 3 months (art. 7). */
    @Transactional
    public CaseView confirm(UUID id, Caller caller) {
        if (!caller.headOfService()) throw new AccessDeniedException("err.forbidden");
        EnforcementCase c = get(id);
        if (c.getStatus() != Status.STOP_ORDERED) throw new IllegalStateException("err.enf.notToConfirm");
        if (today().isAfter(c.getConfirmDueOn())) throw new IllegalStateException("err.enf.confirmLate");
        LocalDate due = today().plusMonths(DECISION_MONTHS);
        c.confirm(today(), caller.subject(), due);
        completeTask(c, "confirmStopOrder", Map.of("confirmed", true));
        cancelConfirmTimer(c);
        record(c, caller, "enf.ev.confirmed", null, LAW + "5.º(3)");
        String role = rules.current().enforcementDecidedBy() == EnforcementDecider.DIRECTOR ? Caller.DIRECTOR : Caller.HEAD_OF_SERVICE;
        notifications.notify(null, role, null, "notif.measureToDecide",
                Map.of("ref", c.getReference(), "caseId", c.getId().toString(), "due", due.toString()), c.getId() + ":toDecide");
        return view(c);
    }

    /**
     * Art. 5(5): the top official refuses to confirm, with reasons; the order to stop ends at once (and the licence,
     * if any, is no longer held).
     */
    @Transactional
    public CaseView notConfirm(UUID id, String note, Caller caller) {
        if (!caller.headOfService()) throw new AccessDeniedException("err.forbidden");
        EnforcementCase c = get(id);
        if (c.getStatus() != Status.STOP_ORDERED) throw new IllegalStateException("err.enf.notToConfirm");
        if (note == null || note.isBlank()) throw new IllegalArgumentException("err.reasonRequired");
        c.notConfirm(note.strip());
        completeTask(c, "confirmStopOrder", Map.of("confirmed", false));
        cancelConfirmTimer(c);
        record(c, caller, "enf.ev.notConfirmed", note.strip(), LAW + "5.º(5)");
        if (c.getApplicationId() != null) licensing.liftEmbargo(c.getApplicationId(), c.getReference());
        return view(c);
    }

    /** Called by the CMMN timer: not confirmed within 7 working days, the stop order lapses (art. 5(3)). */
    @Transactional
    public void onLapsed(String caseId) {
        EnforcementCase c = get(UUID.fromString(caseId));
        if (c.getStatus() != Status.STOP_ORDERED) return; // confirmed meanwhile
        c.lapse();
        events.save(new EnforcementEvent(c.getId(), Instant.now(clock), "system", null, "enf.ev.lapsed", null, LAW + "5.º(3)"));
        if (c.getApplicationId() != null) licensing.liftEmbargo(c.getApplicationId(), c.getReference());
    }

    // ---- Decision (legal setting 17: head of service or Director-General) ---------------------------------

    /** Art. 7: legalise, correct or demolish, with reasons and the deadline the offender has. */
    @Transactional
    public CaseView decide(UUID id, Measure measure, String note, LocalDate deadline, Caller caller) {
        boolean allowed = rules.current().enforcementDecidedBy() == EnforcementDecider.DIRECTOR
                ? caller.director() : caller.headOfService();
        if (!allowed) throw new AccessDeniedException("err.forbidden");
        EnforcementCase c = get(id);
        if (c.getStatus() != Status.CONFIRMED) throw new IllegalStateException("err.enf.notToDecide");
        if (note == null || note.isBlank()) throw new IllegalArgumentException("err.reasonRequired");
        if (deadline == null || !deadline.isAfter(today())) throw new IllegalArgumentException("err.enf.deadline");
        c.decide(measure, note.strip(), deadline, today(), caller.subject());
        completeTask(c, "decideMeasure");
        record(c, caller, "enf.ev.decided." + measure, note.strip(), LAW + "7.º");
        if (c.getApplicationId() != null) {
            publisher.publishEvent(new CaseNotice(c.getApplicationId(), "notif.measureDecided",
                    Map.of("emb", c.getReference(), "measure", measure.name(), "date", deadline.toString())));
        }
        return view(c);
    }

    // ---- Follow-up (technician) ---------------------------------------------------------------------------

    /** Art. 13: links the legalisation application the offender submitted (a normal licence application). */
    @Transactional
    public CaseView linkLegalisation(UUID id, String applicationReference, Caller caller) {
        requireTechnician(caller);
        EnforcementCase c = get(id);
        if (c.getStatus() != Status.DECIDED || c.getDecision() != Measure.LEGALISE) throw new IllegalStateException("err.enf.notLegalising");
        Application a = applications.findByReference(applicationReference.strip())
                .orElseThrow(() -> new IllegalArgumentException("err.applicationNotFound"));
        c.linkLegalisation(a.getId());
        record(c, caller, "enf.ev.legalisationLinked", a.getReference(), LAW + "13.º");
        return view(c);
    }

    /** The measure was carried out (legalised, corrected or demolished): the case closes. */
    @Transactional
    public CaseView close(UUID id, String note, Caller caller) {
        requireTechnician(caller);
        EnforcementCase c = get(id);
        if (c.getStatus() != Status.DECIDED) throw new IllegalStateException("err.enf.notToClose");
        if (note == null || note.isBlank()) throw new IllegalArgumentException("err.reasonRequired");
        if (c.getDecision() == Measure.LEGALISE && c.getLegalisationApplicationId() == null) {
            throw new IllegalStateException("err.enf.legalisationMissing");
        }
        c.close(today(), note.strip());
        completeTask(c, "closeCase");
        if (c.getApplicationId() != null) licensing.liftEmbargo(c.getApplicationId(), c.getReference());
        record(c, caller, "enf.ev.closed", note.strip(), LAW + "7.º");
        return view(c);
    }

    // ---- Measures after the stop order (Law 1/2025 arts. 6(3), 9-13, 16) ----------------------------------

    /** The four conditions of art. 13(4), all required for a transitional stay. */
    static final java.util.Set<String> STAY_CONDITIONS = java.util.Set.of("BUILT_BEFORE_LAW", "SAFE", "NO_MEANS", "NO_RISK");
    static final java.util.Set<String> USE_OPTIONS = java.util.Set.of("CUT_UTILITIES", "SEAL_SPACE");

    /**
     * Orders a measure, by the top official of the service (arts. 6(3), 9, 11, 12, 13(4)). Each kind has the law's
     * conditions and dates; reasons are always required.
     */
    @Transactional
    public CaseView orderMeasure(UUID id, EnforcementMeasure.Kind kind, String reasons, java.util.Set<String> options,
                                 LocalDate until, Caller caller) {
        if (!caller.headOfService()) throw new AccessDeniedException("err.forbidden");
        EnforcementCase c = get(id);
        if (c.getStatus() != Status.CONFIRMED && c.getStatus() != Status.DECIDED) throw new IllegalStateException("err.enf.noMeasureNow");
        if (reasons == null || reasons.isBlank()) throw new IllegalArgumentException("err.reasonRequired");
        java.util.Set<String> opts = options == null ? java.util.Set.of() : options;
        LocalDate today = today();
        LocalDate effective = today;
        LocalDate due = null;
        switch (kind) {
            case SITE_SEALING -> { } // art. 6(3): to enforce the stop order, or on disobedience
            case COERCIVE_DEMOLITION -> { // art. 9: demolition ordered (art. 7(2)) and not carried out in time
                if (c.getDecision() != Measure.DEMOLISH || !today.isAfter(c.getDecisionDeadline())) {
                    throw new IllegalStateException("err.enf.demolitionNotDue");
                }
            }
            case EVICTION -> // art. 11(2)-(3): effective on notice; within 30 days, or at once if imminent risk
                    due = opts.contains("IMMINENT_RISK") ? today : plusDays(today, 30);
            case CESSATION_OF_USE -> { // art. 12(2)-(3): effective 10 days after notice; utilities may be cut, space sealed
                if (!USE_OPTIONS.containsAll(opts)) throw new IllegalArgumentException("err.enf.options");
                effective = plusDays(today, 10);
            }
            case TRANSITIONAL_STAY -> { // art. 13(4): own home or small essential business, all four conditions, <= 5 years
                if (!opts.containsAll(STAY_CONDITIONS)) throw new IllegalArgumentException("err.enf.stayConditions");
                if (until == null || !until.isAfter(today) || until.isAfter(today.plusYears(5))) {
                    throw new IllegalArgumentException("err.enf.stayLength");
                }
                due = until;
            }
        }
        measures.save(new EnforcementMeasure(c.getId(), kind, today, effective, due, reasons.strip(),
                opts.isEmpty() ? null : String.join(",", new java.util.TreeSet<>(opts)), caller.subject()));
        record(c, caller, "enf.ev.measure." + kind, reasons.strip(), LAW + kind.article);
        if (c.getApplicationId() != null) {
            publisher.publishEvent(new CaseNotice(c.getApplicationId(), "notif.measureOrdered",
                    Map.of("emb", c.getReference(), "kind", kind.name(), "date", effective.toString())));
        }
        return view(c);
    }

    /** Art. 10: the costs of a coercive demolition, to pay within 20 days of notice, then collected in court. */
    @Transactional
    public CaseView demolitionCosts(UUID measureId, BigDecimal amount, Caller caller) {
        requireTechnician(caller);
        EnforcementMeasure m = measures.findById(measureId).orElseThrow(() -> new NoSuchElementException("err.enf.notFound"));
        if (m.getKind() != EnforcementMeasure.Kind.COERCIVE_DEMOLITION) throw new IllegalStateException("err.enf.notDemolition");
        if (amount == null || amount.signum() <= 0) throw new IllegalArgumentException("val.tooSmall");
        m.costs(amount, plusDays(today(), 20));
        EnforcementCase c = get(m.getCaseId());
        record(c, caller, "enf.ev.demolitionCosts", "US$ " + amount.toPlainString(), LAW + "10.º");
        return view(c);
    }

    /** Art. 16: a measure was not obeyed (crime of disobedience): recorded for referral to the Public Prosecutor. */
    @Transactional
    public CaseView disobedience(UUID id, String note, Caller caller) {
        requireTechnician(caller);
        EnforcementCase c = get(id);
        if (note == null || note.isBlank()) throw new IllegalArgumentException("err.reasonRequired");
        record(c, caller, "enf.ev.disobedience", note.strip(), LAW + "16.º");
        return view(c);
    }

    // ---- The auto de notícia, notices, complaints and appeals (Law 1/2025 arts. 4, 5, 15) ----------------------

    /**
     * Art. 5(1)-(2): the rest of the auto de notícia: when it was found, the witnesses and the state of the works
     * (the inspector, the offender, the place and the reasons are already on the case). Names are staff-only.
     */
    @Transactional
    public CaseView recordReport(UUID id, Instant foundAt, String witnesses, String worksState, Caller caller) {
        requireTechnician(caller);
        EnforcementCase c = get(id);
        if (foundAt == null || foundAt.isAfter(Instant.now(clock).plusSeconds(3600))) throw new IllegalArgumentException("err.visit.time");
        if (worksState == null || worksState.isBlank()) throw new IllegalArgumentException("err.enf.worksState");
        c.report(foundAt, blankToNull(witnesses), worksState.strip());
        record(c, caller, "enf.ev.report", null, LAW + "5.º(1)-(2)");
        return view(c);
    }

    /** Art. 4: who was told about the stop order and how; art. 5(6): the property owner is also notified. */
    @Transactional
    public CaseView notifyParty(UUID id, EnforcementNotification.Party party, String recipient, LocalDate on,
                                EnforcementNotification.How how, Caller caller) {
        requireTechnician(caller);
        EnforcementCase c = get(id);
        if (recipient == null || recipient.isBlank()) throw new IllegalArgumentException("err.enf.recipient");
        if (on == null || on.isAfter(today()) || on.isBefore(c.getStopOrderOn())) throw new IllegalArgumentException("err.enf.noticeDate");
        notices.save(new EnforcementNotification(c.getId(), party, recipient.strip(), on, how, caller.subject()));
        // the party and the way only: the name stays out of the history (rule 6)
        record(c, caller, "enf.ev.notified", party.name() + " · " + how.name(),
                LAW + (party == EnforcementNotification.Party.OWNER ? "5.º(6)" : "4.º"));
        return view(c);
    }

    /** Art. 15: a complaint, hierarchical appeal or court action against an act of the case. */
    @Transactional
    public CaseView fileAppeal(UUID id, EnforcementAppeal.Kind kind, String against, LocalDate filedOn, String note, Caller caller) {
        requireStaffActor(caller);
        EnforcementCase c = get(id);
        if (against == null || against.isBlank()) throw new IllegalArgumentException("err.enf.against");
        if (filedOn == null || filedOn.isAfter(today()) || filedOn.isBefore(c.getStopOrderOn())) throw new IllegalArgumentException("err.enf.noticeDate");
        appeals.save(new EnforcementAppeal(c.getId(), kind, against.strip(), filedOn, blankToNull(note), caller.subject()));
        record(c, caller, "enf.ev.appealFiled", kind.name(), LAW + "15.º");
        return view(c);
    }

    /** Art. 15: the outcome (the head of service decides complaints and appeals; a court's ruling is recorded the same way). */
    @Transactional
    public CaseView decideAppeal(UUID appealId, EnforcementAppeal.Outcome outcome, String note, Caller caller) {
        if (!caller.headOfService()) throw new AccessDeniedException("err.forbidden");
        EnforcementAppeal a = appeals.findById(appealId).orElseThrow(() -> new NoSuchElementException("err.enf.appealNotFound"));
        if (a.getOutcome() != EnforcementAppeal.Outcome.PENDING) throw new IllegalStateException("err.enf.appealDecided");
        if (outcome == null || outcome == EnforcementAppeal.Outcome.PENDING) throw new IllegalArgumentException("err.enf.outcome");
        if (note == null || note.isBlank()) throw new IllegalArgumentException("err.reasonRequired");
        a.decide(outcome, today(), note.strip(), caller.subject());
        EnforcementCase c = get(a.getCaseId());
        record(c, caller, "enf.ev.appealDecided", a.getKind().name() + " · " + outcome.name(), LAW + "15.º");
        return view(c);
    }

    // ---- Fines (DL 9/2022 art. 46) -------------------------------------------------------------------------

    /** Issues a fine within the legal range of the offence (a company has its own range), with reasons. */
    @Transactional
    public CaseView fine(UUID id, Offence offence, boolean company, BigDecimal amount, String offenderName, String reasons,
                         Caller caller) {
        requireTechnician(caller);
        EnforcementCase c = get(id);
        if (offenderName == null || offenderName.isBlank()) throw new IllegalArgumentException("err.enf.offender");
        if (reasons == null || reasons.isBlank()) throw new IllegalArgumentException("err.reasonRequired");
        if (amount == null || amount.compareTo(offence.min(company)) < 0 || amount.compareTo(offence.max(company)) > 0) {
            throw new IllegalArgumentException("err.enf.fineRange");
        }
        // the payment reference printed on the fine notice: the case reference and the fine's number in the case
        String paymentReference = "MOP-" + c.getReference() + "-" + (fines.findByCaseIdOrderByIssuedOnAsc(c.getId()).size() + 1);
        Fine f = fines.save(new Fine(c.getId(), offence, company, amount, offenderName.strip(), reasons.strip(), today(),
                caller.subject(), paymentReference));
        record(c, caller, "enf.ev.fined", offence.name() + " · US$ " + f.getAmountUsd().toPlainString(), Offence.ARTICLE);
        return view(c);
    }

    /** MOP confirms the fine was paid at the bank or Treasury (same channel as the fees, question 8). */
    @Transactional
    public CaseView finePaid(UUID fineId, Caller caller) {
        requireTechnician(caller);
        Fine f = fines.findById(fineId).orElseThrow(() -> new NoSuchElementException("err.enf.fineNotFound"));
        if (f.getStatus() != Fine.Status.ISSUED) throw new IllegalStateException("err.enf.fineNotOpen");
        f.paid(today(), caller.subject());
        EnforcementCase c = get(f.getCaseId());
        record(c, caller, "enf.ev.finePaid", "US$ " + f.getAmountUsd().toPlainString(), Offence.ARTICLE);
        return view(c);
    }

    /** Art. 46(14): the offender challenged the fine in court; recorded here, decided by the court. */
    @Transactional
    public CaseView fineContested(UUID fineId, Caller caller) {
        requireTechnician(caller);
        Fine f = fines.findById(fineId).orElseThrow(() -> new NoSuchElementException("err.enf.fineNotFound"));
        if (f.getStatus() != Fine.Status.ISSUED) throw new IllegalStateException("err.enf.fineNotOpen");
        f.contested();
        EnforcementCase c = get(f.getCaseId());
        record(c, caller, "enf.ev.fineContested", null, Offence.ARTICLE + "(14)");
        return view(c);
    }

    // ---- Deadline alerts (project rule 2) --------------------------------------------------------------------

    /**
     * Daily, 06:00 Dili: alerts the head of service as the 7-working-day confirmation (art. 5(3)) nears its end, and the
     * decider as the 3-month decision (art. 7) does: at 75%, 90% and overdue, once each.
     */
    @org.springframework.scheduling.annotation.Scheduled(cron = "0 5 6 * * *", zone = "Asia/Dili")
    @Transactional
    public int sweepDeadlines() {
        int sent = 0;
        var cal = calendar.calendar();
        LocalDate today = today();
        for (EnforcementCase c : cases.findAllByOrderByStopOrderOnDescReferenceDesc()) {
            double ratio;
            String role;
            LocalDate due;
            if (c.getStatus() == Status.STOP_ORDERED) {
                ratio = (double) cal.workingDaysBetween(c.getStopOrderOn(), today) / CONFIRM_WORKING_DAYS;
                role = Caller.HEAD_OF_SERVICE;
                due = c.getConfirmDueOn();
            } else if (c.getStatus() == Status.CONFIRMED) {
                long total = java.time.temporal.ChronoUnit.DAYS.between(c.getConfirmedOn(), c.getDecisionDueOn());
                ratio = (double) java.time.temporal.ChronoUnit.DAYS.between(c.getConfirmedOn(), today) / Math.max(1, total);
                role = rules.current().enforcementDecidedBy() == EnforcementDecider.DIRECTOR ? Caller.DIRECTOR : Caller.HEAD_OF_SERVICE;
                due = c.getDecisionDueOn();
            } else {
                continue;
            }
            String level = today.isAfter(due) ? "notif.overdue" : ratio >= 0.9 ? "notif.deadline90" : ratio >= 0.75 ? "notif.deadline75" : null;
            if (level == null) continue;
            String kind = c.getStatus() == Status.STOP_ORDERED ? "EMBARGO_CONFIRMATION" : "ENFORCEMENT_DECISION";
            if (notifications.notify(null, role, null, level,
                    Map.of("ref", c.getReference(), "caseId", c.getId().toString(), "kind", kind, "due", due.toString()),
                    c.getId() + ":" + c.getStatus() + ":" + level)) {
                sent++;
            }
        }
        return sent;
    }

    // ---- Reading -------------------------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<CaseView> list(Caller caller) {
        requireStaff(caller);
        return cases.findAllByOrderByStopOrderOnDescReferenceDesc().stream().map(this::view).toList();
    }

    @Transactional(readOnly = true)
    public CaseView find(UUID id, Caller caller) {
        requireStaff(caller);
        return view(get(id));
    }

    /** Public status by reference (QR on the notice): no names, no description (rule 6). */
    @Transactional(readOnly = true)
    public PublicView publicView(String reference) {
        EnforcementCase c = cases.findByReference(reference).orElseThrow(() -> new NoSuchElementException("err.enf.notFound"));
        return new PublicView(c.getReference(), c.getStatus(), c.getParcelCadastralId(), c.getFinding(), c.getStopOrderOn(),
                c.getConfirmedOn(), c.getDecision(), c.getDecisionDeadline(),
                measures.findByCaseIdOrderByOrderedOnAsc(c.getId()).stream()
                        .map(m -> new PublicMeasure(m.getKind(), m.getEffectiveOn(), m.getDueOn())).toList());
    }

    /** A site visit was recorded for this case (inspector app). */
    @Transactional
    public void noteVisit(UUID caseId, Caller caller) {
        record(get(caseId), caller, "enf.ev.siteVisit", null, LAW + "4.º");
    }

    /** A fine, for staff (the notice PDF). */
    @Transactional(readOnly = true)
    Fine fineOf(UUID fineId, Caller caller) {
        requireStaff(caller);
        return fines.findById(fineId).orElseThrow(() -> new NoSuchElementException("err.enf.fineNotFound"));
    }

    EnforcementCase get(UUID id) {
        return cases.findById(id).orElseThrow(() -> new NoSuchElementException("err.enf.notFound"));
    }

    // ---- helpers ---------------------------------------------------------------------------------------------

    private CaseView view(EnforcementCase c) {
        String appRef = c.getApplicationId() == null ? null : applications.findById(c.getApplicationId()).map(Application::getReference).orElse(null);
        String legRef = c.getLegalisationApplicationId() == null ? null
                : applications.findById(c.getLegalisationApplicationId()).map(Application::getReference).orElse(null);
        return new CaseView(c.getId(), c.getReference(), c.getParcelCadastralId(), c.getLocation(), c.getFinding(),
                c.getDescription(), appRef, c.getStatus(), c.getStopOrderOn(), c.getConfirmDueOn(), c.getConfirmedOn(),
                c.getDecisionDueOn(), c.getDecision(), c.getDecisionNote(), c.getDecisionDeadline(), c.getDecidedOn(), legRef,
                c.getClosedOn(), c.getClosedNote(), rules.current().enforcementDecidedBy(),
                fines.findByCaseIdOrderByIssuedOnAsc(c.getId()).stream().map(f -> new FineView(f.getId(), f.getOffence(),
                        f.isCompany(), f.getMinUsd(), f.getMaxUsd(), f.getAmountUsd(), f.getOffenderName(), f.getReasons(),
                        f.getIssuedOn(), f.getStatus(), f.getPaidOn(), f.getPaymentReference())).toList(),
                events.findByCaseIdOrderByAtAsc(c.getId()).stream().map(e -> new EventView(e.getAt(), e.getActor(),
                        e.getEventKey(), e.getNote(), e.getArticle())).toList(),
                c.getNotConfirmedNote(),
                measures.findByCaseIdOrderByOrderedOnAsc(c.getId()).stream().map(m -> new MeasureView(m.getId(), m.getKind(),
                        m.getOrderedOn(), m.getEffectiveOn(), m.getDueOn(), m.getReasons(), m.getOptions(), m.getCostsUsd(),
                        m.getCostsDueOn())).toList(),
                c.getFoundAt(), c.getWitnesses(), c.getWorksState(),
                notices.findByCaseIdOrderByNotifiedOnAscIdAsc(c.getId()).stream().map(n -> new NotificationView(n.getId(),
                        n.getParty(), n.getRecipient(), n.getNotifiedOn(), n.getHow())).toList(),
                appeals.findByCaseIdOrderByFiledOnAscIdAsc(c.getId()).stream().map(a -> new AppealView(a.getId(), a.getKind(),
                        a.getAgainst(), a.getFiledOn(), a.getNote(), a.getOutcome(), a.getDecidedOn(), a.getDecisionNote())).toList());
    }

    private void record(EnforcementCase c, Caller caller, String key, String note, String article) {
        events.save(new EnforcementEvent(c.getId(), Instant.now(clock), caller.actor(), caller.subject(), key, note, article));
    }

    private void completeTask(EnforcementCase c, String key) {
        completeTask(c, key, Map.of());
    }

    private void completeTask(EnforcementCase c, String key, Map<String, Object> vars) {
        Task t = cmmnTasks.createTaskQuery().caseInstanceId(c.getCaseInstanceId()).taskDefinitionKey(key).singleResult();
        if (t == null) throw new IllegalStateException("err.noSuchStep." + key);
        cmmnTasks.complete(t.getId(), vars);
    }

    /** Confirmed in time: the lapse timer must not fire any more. */
    private void cancelConfirmTimer(EnforcementCase c) {
        cmmnManagement.createTimerJobQuery().caseInstanceId(c.getCaseInstanceId()).list()
                .forEach(j -> cmmnManagement.deleteTimerJob(j.getId()));
    }

    private static void requireTechnician(Caller caller) {
        if (!caller.technician()) throw new AccessDeniedException("err.forbidden");
    }

    /** The inspector or the head of service. */
    private static void requireStaffActor(Caller caller) {
        if (!caller.technician() && !caller.headOfService()) throw new AccessDeniedException("err.forbidden");
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }

    private static void requireStaff(Caller caller) {
        if (!caller.technician() && !caller.director() && !caller.headOfService()) throw new AccessDeniedException("err.forbidden");
    }
}
