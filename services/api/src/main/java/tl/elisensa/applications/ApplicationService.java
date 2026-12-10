package tl.elisensa.applications;

import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import org.springframework.security.access.AccessDeniedException;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.UUID;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.TaskService;
import org.flowable.task.api.Task;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tl.elisensa.applications.ApplicationDtos.ApplicationView;
import tl.elisensa.applications.ApplicationDtos.CompletenessDecision;
import tl.elisensa.applications.ApplicationDtos.CreateApplication;
import tl.elisensa.applications.ApplicationDtos.ExtensionView;
import tl.elisensa.applications.ApplicationDtos.PreliminaryDecision;
import tl.elisensa.applications.ApplicationDtos.QueueItem;
import tl.elisensa.applications.ApplicationDtos.TimelineEntry;
import tl.elisensa.audit.AuditService;
import tl.elisensa.security.Caller;
import tl.elisensa.clock.ClockKind;
import tl.elisensa.clock.ClockState;
import tl.elisensa.clock.LegalClockService;
import tl.elisensa.eligibility.EligibilityRequest;
import tl.elisensa.eligibility.EligibilityResult;
import tl.elisensa.eligibility.EligibilityService;

/**
 * Commands on applications. Status changes happen only here, and only when the licensing
 * workflow (processes/licensing.bpmn20.xml) calls back through {@link LicensingWorkflow}.
 */
@Service
public class ApplicationService {

    static final String PROCESS_KEY = "licensing";
    static final Set<ApplicationStatus> ACTIVE = EnumSet.complementOf(EnumSet.of(
            ApplicationStatus.DRAFT, ApplicationStatus.COMPLETED, ApplicationStatus.REFUSED, ApplicationStatus.LAPSED,
            ApplicationStatus.ARCHIVED));

    private final ApplicationRepository repo;
    private final EligibilityService eligibility;
    private final LegalClockService clocks;
    private final AuditService audit;
    private final RuntimeService runtime;
    private final TaskService tasks;
    private final DeadlineExtensionRepository extensions;
    private final SubmissionDocuments documents;
    private final org.springframework.context.ApplicationEventPublisher events;
    private final InspectionRepository inspections;
    private final tl.elisensa.rules.RulesService rules;
    private final OpinionsGate opinions;
    private final org.flowable.engine.ManagementService management;
    private final WorksExtensionRepository worksExtensions;

    /** Side clock (art. 30) that runs while the works are stopped. */
    static final String STOPPAGE = "STOPPAGE";

    public ApplicationService(ApplicationRepository repo, EligibilityService eligibility, LegalClockService clocks,
                              AuditService audit, RuntimeService runtime, TaskService tasks,
                              DeadlineExtensionRepository extensions, SubmissionDocuments documents,
                              org.springframework.context.ApplicationEventPublisher events,
                              InspectionRepository inspections, tl.elisensa.rules.RulesService rules, OpinionsGate opinions,
                              org.flowable.engine.ManagementService management, WorksExtensionRepository worksExtensions) {
        this.management = management;
        this.worksExtensions = worksExtensions;
        this.inspections = inspections;
        this.rules = rules;
        this.opinions = opinions;
        this.repo = repo;
        this.eligibility = eligibility;
        this.clocks = clocks;
        this.audit = audit;
        this.runtime = runtime;
        this.tasks = tasks;
        this.extensions = extensions;
        this.documents = documents;
        this.events = events;
    }

    // ---- Applicant commands ------------------------------------------------------------------

    @Transactional
    public ApplicationView createDraft(CreateApplication c, Caller caller) {
        // Q11, art. 25: the works period stated must be within the maximum in force.
        if (c.worksMonths() != null && c.worksMonths() > rules.current().maxWorksMonths()) {
            throw new IllegalArgumentException("err.worksMonthsMax");
        }
        String reference = "LC-%d-%04d".formatted(clocks.today().getYear(), repo.nextReferenceNumber());
        Application a = repo.save(new Application(reference, caller.subject(), c.applicantName(), c.applicantIdNumber(),
                c.parcelCadastralId(), c.workType(), c.buildingUse(), c.floors(), c.grossAreaM2(), c.costUsd(),
                c.description(), clocks.today()));
        a.recordFacts(c.urban(), c.riskZone(), c.externalInfra(), c.envRisk(),
                c.ownerIsApplicant() == null || c.ownerIsApplicant(), c.landTitled() == null || c.landTitled());
        a.setWorksMonths(c.worksMonths()); // art. 25, stated by the applicant

        audit.record(a.getId(), "applicant", "ev.created", null, null);
        return view(a);
    }

    /**
     * Submits a draft. The eligibility table decides the regime from the facts stored with the draft; works that
     * are exempt, public or not allowed cannot be submitted as a licence application. The stage-1 documents
     * required by the checklist must be in (art. 10(2), R8). The request body is no longer used for the facts.
     */
    @Transactional
    public ApplicationView submit(UUID id, CreateApplication ignored, Caller caller) {
        Application a = owned(id, caller);
        if (a.getStatus() != ApplicationStatus.DRAFT) throw new IllegalStateException("err.notDraft");
        EligibilityResult e = eligibility.check(eligibilityRequest(a));
        if (!e.outcome().equals("FULL") && !e.outcome().equals("SIMPLIFIED")) {
            throw new IllegalStateException("err.notLicensable." + e.outcome());
        }
        documents.requireComplete(a, e.outcome(), 1);
        a.markSubmitted(clocks.today(), e.outcome());
        a.freezeRules(rules.currentVersion()); // ADR 0016: the case keeps the legal settings in force today
        var process = runtime.startProcessInstanceByKey(PROCESS_KEY, a.getId().toString(),
                Map.of("applicationId", a.getId().toString(), "regime", e.outcome(),
                        "applicantSub", a.getOwnerSubject(), "direct", direct(a)));
        a.linkProcess(process.getId());
        return view(a);
    }

    /** The applicant has replaced the documents MOP asked for (art. 13(3)). */
    @Transactional
    public ApplicationView submitCorrections(UUID id, Caller caller) {
        Application a = owned(id, caller);
        completeTask(a, "applicantCorrections", Map.of());
        return view(get(id));
    }

    // ---- Officer commands --------------------------------------------------------------------

    @Transactional
    public ApplicationView decideCompleteness(UUID id, CompletenessDecision d, Caller caller) {
        requireTechnician(caller);
        Application a = get(id);
        completeTask(a, "completenessCheck", Map.of(
                "completenessOutcome", d.outcome(),
                "officerNote", d.note() == null ? "" : d.note()));
        return view(get(id));
    }

    /**
     * Decision on the preliminary design (art. 13(4)), taken by MOP within 90 working days of receipt, after
     * the external opinions (art. 15). Refusal needs written reasons (R17). Pending or unfavourable opinions
     * do not block the decision: how they bind MOP is not settled in the documents (question for MOP).
     */
    @Transactional
    public ApplicationView decidePreliminary(UUID id, PreliminaryDecision d, Caller caller) {
        requireTechnician(caller);
        Application a = get(id);
        boolean hasNote = d.note() != null && !d.note().isBlank();
        if (d.outcome().equals("REFUSE") && !hasNote) throw new IllegalArgumentException("err.reasonRequired");
        opinions.requireDecidable(a, rulesOf(a), d.outcome()); // Q4: the setting on opinions in force for this case
        completeTask(a, "preliminaryDecision", Map.of(
                "prelimOutcome", d.outcome(),
                "officerNote", hasNote ? d.note().strip() : ""));
        return view(get(id));
    }

    /** Work queue: applications where the administration must act first, ordered by days left. */
    @Transactional(readOnly = true)
    public List<QueueItem> queue(Caller caller) {
        requireTechnician(caller);
        return repo.findByStatusIn(ACTIVE).stream()
                .map(this::queueItem)
                .sorted(Comparator.comparingInt(ApplicationService::urgency))
                .toList();
    }

    /**
     * The caller's own applications, newest first (privacy: only the owner's, never another person's;
     * staff see their own too, which is normally none). Lets the applicant come back to a case (art. 10).
     */
    @Transactional(readOnly = true)
    public List<QueueItem> mine(Caller caller) {
        return repo.findByOwnerSubjectOrderByCreatedOnDescReferenceDesc(caller.subject()).stream()
                .map(this::queueItem)
                .toList();
    }

    @Transactional(readOnly = true)
    public ApplicationView find(UUID id, Caller caller) {
        return view(readable(id, caller));
    }

    // ---- Called by the workflow (LicensingWorkflow) ---------------------------------------------

    @Transactional
    void onSubmitted(UUID id) {
        Application a = get(id);
        a.moveTo(ApplicationStatus.SUBMITTED);
        clocks.start(id, ClockKind.COMPLETENESS_CHECK, a.getSubmittedOn() != null ? a.getSubmittedOn() : clocks.today());
        audit.record(id, "applicant", "ev.submitted", a.getRegime(), "DL 9/2022, art. 10.º");
    }

    @Transactional
    void onCorrectionsRequested(UUID id, String note) {
        get(id).moveTo(ApplicationStatus.WAITING_APPLICANT);
        clocks.pause(id);
        audit.record(id, "officer", "ev.itemsRequested", note, ClockKind.APPLICANT_CORRECTIONS.article);
    }

    @Transactional
    void onCorrectionsSubmitted(UUID id) {
        get(id).moveTo(ApplicationStatus.SUBMITTED);
        clocks.resume(id);
        audit.record(id, "applicant", "ev.answered", null, ClockKind.APPLICANT_CORRECTIONS.article);
    }

    @Transactional
    void onComplete(UUID id, String note) {
        Application a = get(id);
        a.moveTo(ApplicationStatus.CONSULTATIONS);
        // art. 13(4): 90 working days counted from receipt of the application.
        clocks.start(id, ClockKind.PRELIMINARY_DECISION, a.getSubmittedOn());
        audit.record(id, "officer", "ev.complete", note, "DL 9/2022, art. 13.º(2)");
    }

    @Transactional
    void onPrelimApproved(UUID id, String note) {
        get(id).moveTo(ApplicationStatus.PRELIM_APPROVED);
        clocks.stopAll(id); // the decision also ends any opinion still open (art. 15)
        // art. 16(1): the applicant has 6 months to submit the technical designs.
        clocks.start(id, ClockKind.TECHNICAL_DESIGNS, clocks.today());
        audit.record(id, "officer", "ev.prelimApproved", note, "DL 9/2022, art. 13.º(4)");
    }

    @Transactional
    void onPrelimRefused(UUID id, String note) {
        get(id).moveTo(ApplicationStatus.REFUSED);
        clocks.stopAll(id);
        audit.record(id, "officer", "ev.prelimRefused", note, "DL 9/2022, art. 13.º(4)");
    }

    @Transactional
    void onTechSubmitted(UUID id) {
        Application a = get(id);
        a.moveTo(ApplicationStatus.TECH_REVIEW);
        // Q7, art. 22(6): the 120 working days count from the technical designs (default) or from the application,
        // as the legal settings of this case say; silence until then is a tacit refusal (see onTacitRefusal).
        boolean fromApplication = rulesOf(a).licenceClockFrom() == tl.elisensa.rules.RuleSet.ClockStart.APPLICATION;
        clocks.start(id, ClockKind.LICENCE_DECISION, fromApplication ? a.getSubmittedOn() : clocks.today());
        audit.record(id, "applicant", "ev.techSubmitted", null, "DL 9/2022, art. 16.º(1)");
    }

    @Transactional
    void onLicenceApproved(UUID id, String note) {
        get(id).moveTo(ApplicationStatus.LICENCE_APPROVED);
        clocks.stopAll(id); // also closes any opinion still open on a direct case (Q1)
        // art. 21(3): the applicant has one year to ask for the licence document and pay the fees.
        clocks.start(id, ClockKind.COLLECT_LICENCE, clocks.today());
        audit.record(id, "director", "ev.licenceApproved", note, "DL 9/2022, art. 20.º");
        events.publishEvent(new LicenceApproved(id)); // fees module freezes the fee notice (arts. 24, 29)
    }

    /**
     * Q1, art. 11: a simplified-regime case whose settings skip the preliminary decision goes from the completeness check
     * straight to the licence decision (consultations happen there). The 120 working days start as question 7 says.
     */
    @Transactional
    void onCompleteDirect(UUID id, String note) {
        Application a = get(id);
        a.moveTo(ApplicationStatus.TECH_REVIEW);
        boolean fromApplication = rulesOf(a).licenceClockFrom() == tl.elisensa.rules.RuleSet.ClockStart.APPLICATION;
        clocks.start(id, ClockKind.LICENCE_DECISION, fromApplication ? a.getSubmittedOn() : clocks.today());
        audit.record(id, "officer", "ev.completeDirect", note, "DL 9/2022, art. 11.º");
    }

    /** Q6, art. 16(1): the technical designs are late and the settings make the application lapse. */
    @Transactional
    void onDesignsLapsed(UUID id) {
        get(id).moveTo(ApplicationStatus.LAPSED);
        clocks.stopAll(id);
        audit.record(id, "system", "ev.designsLapsed", null, "DL 9/2022, art. 16.º(1)");
    }

    /** Q6: the technical designs are late; a last notice of N working days before archiving. */
    @Transactional
    void onArchiveNotice(UUID id) {
        Application a = get(id);
        int days = rulesOf(a).archiveNoticeDays();
        clocks.start(id, ClockKind.DESIGNS_LAST_NOTICE, clocks.today(), days);
        audit.record(id, "system", "ev.archiveNotice", String.valueOf(days), "DL 9/2022, art. 16.º(1)");
    }

    /** Q6: no technical designs after the last notice: the application is archived. */
    @Transactional
    void onArchived(UUID id) {
        get(id).moveTo(ApplicationStatus.ARCHIVED);
        clocks.stopAll(id);
        audit.record(id, "system", "ev.archived", null, "DL 9/2022, art. 16.º(1)");
    }

    /**
     * Law 1/2025 art. 4: a stop order on these licensed works (called by the enforcement module). Works actions are
     * refused while it holds; the licensing workflow is not moved, so it resumes where it was.
     */
    @Transactional
    public boolean applyEmbargo(UUID id, String enforcementReference) {
        Application a = get(id);
        if (a.getStatus() != ApplicationStatus.LICENCE_ISSUED && a.getStatus() != ApplicationStatus.WORKS) return false;
        a.embargo(enforcementReference, clocks.today());
        audit.record(id, "officer", "ev.embargo", enforcementReference, "Lei 1/2025, art. 4.º");
        return true;
    }

    /** The stop order lapsed (art. 5(3)) or its case closed: the works may go on. */
    @Transactional
    public void liftEmbargo(UUID id, String enforcementReference) {
        Application a = get(id);
        if (!enforcementReference.equals(a.getEmbargoReference())) return;
        a.liftEmbargo();
        audit.record(id, "system", "ev.embargoLifted", enforcementReference, "Lei 1/2025, art. 5.º(3)");
    }

    /** Refuses a works action while a stop order holds (art. 4). */
    void requireNoEmbargo(Application a) {
        if (a.getEmbargoReference() != null) throw new IllegalStateException("err.embargoed");
    }

    /** Q1: this case goes straight to the licence decision (simplified regime, settings say so). */
    public boolean direct(Application a) {
        return "SIMPLIFIED".equals(a.getRegime()) && rulesOf(a).simplifiedSkipsPrelim();
    }

    /** Q4 on the licence proposal of a direct case (no preliminary decision to hold the opinions). */
    public void requireOpinionsAllow(Application a, String outcome) {
        opinions.requireDecidable(a, rulesOf(a), outcome);
    }

    /** BPMN timers that follow the running case clock (moved when the clock pauses or resumes). */
    static final Set<String> CASE_CLOCK_TIMERS = Set.of("prelimDue", "tacitRefusalDue");
    private static final String FAR_FUTURE = "2099-12-31T08:00";

    /**
     * Q3 WAIT, art. 15: pauses MOP's clock while an opinion is overdue; its deadline timers wait too (a paused clock
     * must not trigger a tacit refusal).
     */
    public void pauseForOpinions(Application a) {
        if (clocks.currentState(a.getId()).map(ClockState::paused).orElse(true)) return;
        clocks.pause(a.getId());
        moveCaseTimers(a, FAR_FUTURE);
        audit.record(a.getId(), "system", "ev.clockPausedForOpinions", null, "DL 9/2022, art. 15.º");
    }

    /** Q3 WAIT: the overdue opinions are in; MOP's clock and its timers run again. */
    public void resumeAfterOpinions(Application a) {
        if (!clocks.currentState(a.getId()).map(ClockState::paused).orElse(false)) return;
        clocks.resume(a.getId());
        moveCaseTimers(a, clocks.dueIso(a.getId()));
        audit.record(a.getId(), "system", "ev.clockResumed", null, "DL 9/2022, art. 15.º");
    }

    private void moveCaseTimers(Application a, String iso) {
        management.createTimerJobQuery().processInstanceId(a.getProcessInstanceId()).list().stream()
                .filter(j -> CASE_CLOCK_TIMERS.contains(j.getElementId()))
                .forEach(j -> management.rescheduleTimeDateJob(j.getId(), iso));
    }

    /** MOP confirmed the payment: it has 20 working days to issue the licence document (art. 26). */
    @Transactional
    void onPaymentConfirmed(UUID id) {
        clocks.start(id, ClockKind.ISSUE_LICENCE, clocks.today());
        audit.record(id, "officer", "ev.paid", null, "DL 9/2022, art. 24.º");
    }

    /** Art. 26: licence issued, with its number. Art. 30: works must start within 90 working days. */
    @Transactional
    void onLicenceIssued(UUID id) {
        Application a = get(id);
        String number = "LIC-%d-%04d".formatted(clocks.today().getYear(), repo.nextLicenceNumber());
        a.issueLicence(number, clocks.today());
        a.moveTo(ApplicationStatus.LICENCE_ISSUED);
        clocks.start(id, ClockKind.START_WORKS, clocks.today());
        audit.record(id, "officer", "ev.licenceIssued", number, "DL 9/2022, art. 26.º");
        events.publishEvent(new DocumentIssued(id, DocumentIssued.Kind.LICENCE)); // archived once (licence module)
    }

    /** Art. 30: works started; the works period of the licence (art. 25) starts counting. */
    @Transactional
    void onWorksStarted(UUID id) {
        Application a = get(id);
        a.startWorks(clocks.today());
        a.moveTo(ApplicationStatus.WORKS);
        clocks.start(id, ClockKind.WORKS_PERIOD, a.getWorksStartedOn(), worksLimit(a));
        audit.record(id, "applicant", "ev.worksStarted", null, "DL 9/2022, art. 30.º");
    }

    /** Art. 38: the holder asks for the final inspection; MOP has 30 working days. */
    @Transactional
    void onInspectionRequested(UUID id) {
        get(id).moveTo(ApplicationStatus.INSPECTION_REQUESTED);
        clocks.start(id, ClockKind.FINAL_INSPECTION, clocks.today());
        audit.record(id, "applicant", "ev.inspectionRequested", null, "DL 9/2022, art. 38.º");
    }

    /** Art. 39: the inspection found things to correct; works continue within the same works period. */
    @Transactional
    void onInspectionCorrections(UUID id, String note) {
        Application a = get(id);
        a.moveTo(ApplicationStatus.WORKS);
        clocks.start(id, ClockKind.WORKS_PERIOD, a.getWorksStartedOn(), worksLimit(a));
        audit.record(id, "officer", "ev.inspectionCorrections", note, "DL 9/2022, art. 39.º");
    }

    /** Art. 39 and 43: works approved; MOP issues the use licence within 30 working days. */
    @Transactional
    void onInspectionApproved(UUID id, String note) {
        get(id).moveTo(ApplicationStatus.INSPECTION_APPROVED);
        clocks.start(id, ClockKind.USE_LICENCE, clocks.today());
        audit.record(id, "officer", "ev.inspectionApproved", note, "DL 9/2022, art. 39.º");
    }

    /** Art. 43: use licence issued with its number; the procedure ends. */
    @Transactional
    void onUseLicenceIssued(UUID id) {
        Application a = get(id);
        String number = "UL-%d-%04d".formatted(clocks.today().getYear(), repo.nextUseLicenceNumber());
        a.issueUseLicence(number, clocks.today());
        a.moveTo(ApplicationStatus.COMPLETED);
        clocks.stopAll(id);
        audit.record(id, "officer", "ev.useLicenceIssued", number, "DL 9/2022, art. 43.º");
        events.publishEvent(new DocumentIssued(id, DocumentIssued.Kind.USE_LICENCE));
    }

    /**
     * Art. 30: MOP declares the licence lapsed (works not started in 90 working days, or stopped for more than 30).
     * Owner's choice (19 Nov 2026): a person decides, with reasons; the system only flags the ground.
     */
    @Transactional
    void onLapseDeclared(UUID id, String note, String actor) {
        get(id).moveTo(ApplicationStatus.LAPSED);
        clocks.stopAll(id);
        audit.record(id, actor, "ev.lapseDeclared", note, "DL 9/2022, art. 30.º"); // Q12: officer, director or system
    }

    /** Art. 30: the licence lapses when it is not collected (fees paid) within one year of approval. */
    @Transactional
    void onLapsed(UUID id) {
        get(id).moveTo(ApplicationStatus.LAPSED);
        clocks.stopAll(id);
        audit.record(id, "system", "ev.lapsed", null, "DL 9/2022, art. 30.º");
    }

    @Transactional
    void onLicenceRefused(UUID id, String note) {
        get(id).moveTo(ApplicationStatus.REFUSED);
        clocks.stopAll(id);
        audit.record(id, "director", "ev.refused", note, "DL 9/2022, art. 20.º");
    }

    /**
     * Art. 22(6)-(7): no decision within 120 working days counts as a refusal. The applicant can challenge it
     * (complaint or hierarchical appeal, art. 44). Project rule 2.
     */
    @Transactional
    void onTacitRefusal(UUID id) {
        get(id).moveTo(ApplicationStatus.REFUSED);
        clocks.stopAll(id);
        audit.record(id, "system", "ev.tacitRefusal", null, "DL 9/2022, art. 22.º(6)-(7)");
    }

    @Transactional
    void onOverdue(UUID id) {
        audit.record(id, "system", "ev.overdue", null,
                clocks.current(id).map(c -> c.getKind().article).orElse(null));
    }

    // ---- helpers -----------------------------------------------------------------------------

    /** The applicant's own application. Someone else's looks exactly like one that does not exist. */
    /** The regime: decided at submission; before that, what the eligibility table gives for the stored facts. */
    public String regimeOf(Application a) {
        return a.getRegime() != null ? a.getRegime() : eligibility.check(eligibilityRequest(a)).outcome();
    }

    private static EligibilityRequest eligibilityRequest(Application a) {
        return new EligibilityRequest(a.getWorkType(), a.isRiskZone(), false, a.isUrban(), false,
                a.getCostUsd().doubleValue(), a.isExternalInfra(), a.getFloors(), a.isEnvRisk(),
                a.getGrossAreaM2().doubleValue());
    }

    /** For other modules (fees): the application itself, without an access check; callers check access. */
    public Application byId(UUID id) {
        return get(id);
    }

    /** For other modules (fees): completes the open workflow step of this application. */
    public void completeStep(Application a, String taskKey, Map<String, Object> vars) {
        completeTask(a, taskKey, vars);
    }

    /** For other modules (documents): the caller's own application, or not found. */
    public Application requireOwner(UUID id, Caller caller) {
        return owned(id, caller);
    }

    /** For other modules (documents): readable by the owner and MOP staff, otherwise not found. */
    public Application requireReadable(UUID id, Caller caller) {
        return readable(id, caller);
    }

    Application owned(UUID id, Caller caller) {
        Application a = get(id);
        if (caller.staff() || !a.getOwnerSubject().equals(caller.subject())) {
            throw new NoSuchElementException("err.applicationNotFound");
        }
        return a;
    }

    /** Applicants read their own applications; MOP staff (technicians, Director-General) read all. */
    private Application readable(UUID id, Caller caller) {
        Application a = get(id);
        if (!caller.staff() && !caller.subject().equals(a.getOwnerSubject())) {
            throw new NoSuchElementException("err.applicationNotFound");
        }
        return a;
    }

    private static void requireTechnician(Caller caller) {
        if (!caller.technician()) throw new AccessDeniedException("err.forbidden");
    }

    Application get(UUID id) {
        return repo.findById(id).orElseThrow(() -> new NoSuchElementException("err.applicationNotFound"));
    }

    /** Completes whichever of these steps is open (e.g. the technical designs before or after the deadline). */
    void completeAnyTask(Application a, Map<String, Object> vars, String... taskKeys) {
        for (String k : taskKeys) {
            Task t = tasks.createTaskQuery().processInstanceId(a.getProcessInstanceId()).taskDefinitionKey(k).singleResult();
            if (t != null) {
                tasks.complete(t.getId(), vars);
                return;
            }
        }
        throw new IllegalStateException("err.noSuchStep." + taskKeys[0]);
    }

    void completeTask(Application a, String taskKey, Map<String, Object> vars) {
        if (a.getProcessInstanceId() == null) throw new IllegalStateException("err.notSubmitted");
        Task t = tasks.createTaskQuery()
                .processInstanceId(a.getProcessInstanceId())
                .taskDefinitionKey(taskKey)
                .singleResult();
        if (t == null) throw new IllegalStateException("err.noSuchStep." + taskKey);
        tasks.complete(t.getId(), vars);
    }

    /** Art. 25: the works period in months (the configured default for cases made before Sprint 6). */
    public int worksMonths(Application a) {
        return a.getWorksMonths() != null ? a.getWorksMonths() : rulesOf(a).defaultWorksMonths();
    }

    /** Art. 30: the works period in months including a granted extension (the WORKS_PERIOD clock's limit). */
    int worksLimit(Application a) {
        return worksMonths(a) + worksExtensions.findById(a.getId()).map(WorksExtension::addedMonths).orElse(0);
    }

    /** The legal settings of this case: frozen at submission (ADR 0016), the current ones while a draft. */
    public tl.elisensa.rules.RuleSet rulesOf(Application a) {
        return rules.at(a.getRulesVersion());
    }

    /** The clock to show: a works stoppage (art. 30) outranks the works period while it runs. */
    private ClockState shownClock(UUID id) {
        return clocks.sideState(id, STOPPAGE).or(() -> clocks.currentState(id)).orElse(null);
    }

    /** Art. 30: a ground for MOP to declare the licence lapsed exists now. */
    boolean lapseGround(Application a) {
        if (a.getStatus() == ApplicationStatus.LICENCE_ISSUED) {
            return clocks.currentState(a.getId())
                    .filter(c -> c.kind() == ClockKind.START_WORKS && c.overdue()).isPresent();
        }
        if (a.getStatus() == ApplicationStatus.WORKS && a.getWorksStoppedOn() != null) {
            return clocks.sideState(a.getId(), STOPPAGE).filter(ClockState::overdue).isPresent();
        }
        return false;
    }

    private static int urgency(QueueItem q) {
        ClockState c = q.clock();
        if (c == null || c.paused() || c.owner() != ClockKind.Owner.ADMINISTRATION) return Integer.MAX_VALUE;
        return c.left();
    }

    QueueItem queueItem(Application a) {
        return new QueueItem(a.getId(), a.getReference(), a.getApplicantName(), a.getParcelCadastralId(),
                a.getWorkType(), a.getBuildingUse(), a.getFloors(), a.getGrossAreaM2(), a.getStatus(),
                shownClock(a.getId()));
    }

    ApplicationView view(Application a) {
        List<TimelineEntry> timeline = audit.timeline(a.getId()).stream()
                .map(e -> new TimelineEntry(e.getAt(), e.getActor(), e.getEventKey(), e.getNote(), e.getArticle()))
                .toList();
        return new ApplicationView(a.getId(), a.getReference(), a.getApplicantName(), a.getParcelCadastralId(),
                a.getWorkType(), a.getBuildingUse(), a.getFloors(), a.getGrossAreaM2(), a.getCostUsd(),
                a.getDescription(), a.getRegime(), a.getStatus(), a.getCreatedOn(), a.getSubmittedOn(),
                shownClock(a.getId()),
                extensions.findByApplicationId(a.getId())
                        .map(x -> new ExtensionView(x.getRequestedOn(), x.getReason(), x.getDecidedOn(), x.getGranted(),
                                x.getGrantedMonths(), x.getNote()))
                        .orElse(null),
                a.getLicenceNumber(), a.getLicenceIssuedOn(),
                new tl.elisensa.applications.ApplicationDtos.WorksView(worksMonths(a), a.getWorksStartedOn(),
                        a.getWorksStoppedOn(), lapseGround(a),
                        worksExtensions.findById(a.getId())
                                .map(x -> new ExtensionView(x.getRequestedOn(), x.getReason(), x.getDecidedOn(), x.getGranted(),
                                        x.getGrantedMonths(), x.getNote()))
                                .orElse(null),
                        inspections.shown(a.getId())
                                .map(Inspection::view).orElse(null)),
                a.getUseLicenceNumber(), a.getUseLicenceIssuedOn(),
                a.getRulesVersion(), a.getRegime() != null && direct(a),
                a.getEmbargoReference(), a.getEmbargoedOn(),
                timeline);
    }
}
