package tl.elisensa.applications;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.flowable.engine.ManagementService;
import org.flowable.engine.TaskService;
import org.flowable.job.api.Job;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tl.elisensa.applications.ApplicationDtos.ApplicationView;
import tl.elisensa.applications.ApplicationDtos.ExtensionDecision;
import tl.elisensa.applications.ApplicationDtos.LicenceDecision;
import tl.elisensa.applications.ApplicationDtos.QueueItem;
import tl.elisensa.audit.AuditService;
import tl.elisensa.clock.ClockKind;
import tl.elisensa.clock.LegalClockService;
import tl.elisensa.security.Caller;

/**
 * Second stage of the licence (DL 9/2022, arts. 16-22): technical designs, the one extension of their period,
 * the technician's proposal and the Director-General's decision (art. 20). Silence for 120 working days after
 * the technical designs arrive is a tacit refusal (art. 22(6)-(7)): see the BPMN timer and
 * {@link ApplicationService#onTacitRefusal}.
 */
@Service
public class LicenceStageService {

    private static final String ART_16 = "DL 9/2022, art. 16.º(1)";

    private final ApplicationService applications;
    private final DeadlineExtensionRepository extensions;
    private final LegalClockService clocks;
    private final AuditService audit;
    private final TaskService tasks;
    private final ManagementService management;
    private final SubmissionDocuments documents;
    /** Not yet set by MOP (open question): illustrative, kept in configuration (project rule 5). */

    public LicenceStageService(ApplicationService applications, DeadlineExtensionRepository extensions,
                               LegalClockService clocks, AuditService audit, TaskService tasks,
                               ManagementService management, SubmissionDocuments documents) {
        this.applications = applications;
        this.extensions = extensions;
        this.clocks = clocks;
        this.audit = audit;
        this.tasks = tasks;
        this.management = management;
        this.documents = documents;
    }

    // ---- Applicant ---------------------------------------------------------------------------

    /** Art. 16(1): the applicant sends the technical designs; the art. 17 documents of the checklist must be in. */
    @Transactional
    public ApplicationView submitTechnicalDesigns(UUID id, Caller caller) {
        Application a = applications.owned(id, caller);
        if (a.getStatus() != ApplicationStatus.PRELIM_APPROVED) throw new IllegalStateException("err.noTechDesignsPeriod");
        documents.requireComplete(a, a.getRegime(), 2);
        applications.completeAnyTask(a, Map.of(), "technicalDesigns", "technicalDesignsLate", "technicalDesignsLast");
        return applications.view(applications.get(id));
    }

    /** Art. 16(1): asks, once, for more time to send the technical designs. */
    @Transactional
    public ApplicationView requestExtension(UUID id, String reason, Caller caller) {
        Application a = applications.owned(id, caller);
        if (a.getStatus() != ApplicationStatus.PRELIM_APPROVED) throw new IllegalStateException("err.noTechDesignsPeriod");
        if (extensions.findByApplicationId(id).isPresent()) throw new IllegalStateException("err.extensionAlreadyRequested");
        if (reason == null || reason.isBlank()) throw new IllegalArgumentException("err.reasonRequired");
        extensions.save(new DeadlineExtension(id, reason.strip(), clocks.today(), caller.subject()));
        audit.record(id, caller.actor(), "ev.extensionRequested", reason.strip(), ART_16);
        return applications.view(a);
    }

    // ---- MOP technician ----------------------------------------------------------------------

    /** Grants (moving the deadline and its BPMN timer) or refuses the extension, with reasons if refused. */
    @Transactional
    public ApplicationView decideExtension(UUID id, ExtensionDecision d, Caller caller) {
        Application a = applications.get(id);
        var rules = applications.rulesOf(a);
        // Q5, art. 16(1): the technician (default) or the Director-General decides, as this case's settings say.
        boolean allowed = rules.extensionGrantedBy() == tl.elisensa.rules.RuleSet.Decider.DIRECTOR ? caller.director() : caller.technician();
        if (!allowed) throw new AccessDeniedException("err.forbidden");
        int maxExtensionMonths = rules.extensionMaxMonths();
        DeadlineExtension ext = extensions.findByApplicationId(id)
                .orElseThrow(() -> new IllegalStateException("err.noExtensionRequest"));
        if (ext.isDecided()) throw new IllegalStateException("err.extensionDecided");
        if (a.getStatus() != ApplicationStatus.PRELIM_APPROVED) throw new IllegalStateException("err.noTechDesignsPeriod");
        String note = d.note() == null || d.note().isBlank() ? null : d.note().strip();
        if (d.grant()) {
            int months = d.months() == null ? 0 : d.months();
            if (months < 1 || months > maxExtensionMonths) throw new IllegalArgumentException("err.extensionLength");
            clocks.extendCurrent(id, ClockKind.TECHNICAL_DESIGNS, months);
            rescheduleDeadlineTimer(a);
            ext.decide(true, months, note, caller.subject(), clocks.today());
            audit.record(id, caller.actor(), "ev.extensionGranted", months + (note == null ? "" : " - " + note), ART_16);
        } else {
            if (note == null) throw new IllegalArgumentException("err.reasonRequired");
            ext.decide(false, null, note, caller.subject(), clocks.today());
            audit.record(id, caller.actor(), "ev.extensionRefused", note, ART_16);
        }
        return applications.view(a);
    }

    /** The technician's proposal on the technical designs; the Director-General decides (art. 20). */
    @Transactional
    public ApplicationView proposeLicence(UUID id, LicenceDecision d, Caller caller) {
        requireTechnician(caller);
        Application a = applications.get(id);
        String note = reasons(d);
        if (d.worksMonths() != null && d.worksMonths() > applications.rulesOf(a).maxWorksMonths()) {
            throw new IllegalArgumentException("err.worksMonthsMax"); // Q11, art. 25
        }
        if ("APPROVE".equals(d.outcome()) && d.worksMonths() != null && d.worksMonths() != applications.worksMonths(a)) {
            a.setWorksMonths(d.worksMonths()); // art. 25: the licence states the works period
            audit.record(id, caller.actor(), "ev.worksMonthsChanged", String.valueOf(d.worksMonths()), "DL 9/2022, art. 25.º");
        }
        if (applications.direct(a)) applications.requireOpinionsAllow(a, d.outcome()); // Q1 + Q4
        applications.completeTask(a, "technicalReview", Map.of("proposal", d.outcome(), "officerNote", note));
        audit.record(id, caller.actor(), "ev.licenceProposed." + d.outcome(), note, "DL 9/2022, art. 20.º");
        return applications.view(applications.get(id));
    }

    /** Art. 26: MOP issues the licence document once the payment is confirmed. */
    @Transactional
    public ApplicationView issueLicence(UUID id, Caller caller) {
        requireTechnician(caller);
        Application a = applications.get(id);
        applications.completeTask(a, "issueLicence", Map.of());
        return applications.view(applications.get(id));
    }

    // ---- Director-General --------------------------------------------------------------------

    /** Applications waiting for the Director-General's decision, most urgent (fewest days left) first. */
    @Transactional(readOnly = true)
    public List<QueueItem> directorQueue(Caller caller) {
        requireDirector(caller);
        return tasks.createTaskQuery().taskDefinitionKey("licenceDecision").list().stream()
                .map(t -> applications.get(UUID.fromString(
                        (String) tasks.getVariable(t.getId(), "applicationId"))))
                .map(applications::queueItem)
                .sorted(Comparator.comparingInt(q -> q.clock() == null ? Integer.MAX_VALUE : q.clock().left()))
                .toList();
    }

    /** Art. 20: the competent Director-General decides. A refusal needs written reasons (R17). */
    @Transactional
    public ApplicationView decideLicence(UUID id, LicenceDecision d, Caller caller) {
        requireDirector(caller);
        Application a = applications.get(id);
        applications.completeTask(a, "licenceDecision", Map.of("licenceOutcome", d.outcome(), "officerNote", reasons(d)));
        return applications.view(applications.get(id));
    }

    // ---- helpers -----------------------------------------------------------------------------

    private static String reasons(LicenceDecision d) {
        boolean hasNote = d.note() != null && !d.note().isBlank();
        if (d.outcome().equals("REFUSE") && !hasNote) throw new IllegalArgumentException("err.reasonRequired");
        return hasNote ? d.note().strip() : "";
    }

    /** The BPMN deadline timer was set from the old due date: move it to the new one. */
    private void rescheduleDeadlineTimer(Application a) {
        List<Job> timers = management.createTimerJobQuery().processInstanceId(a.getProcessInstanceId()).list();
        for (Job j : timers) {
            if ("techDesignsDue".equals(j.getElementId())) {
                management.rescheduleTimeDateJob(j.getId(), clocks.dueIso(a.getId()));
            }
        }
    }

    private static void requireTechnician(Caller caller) {
        if (!caller.technician()) throw new AccessDeniedException("err.forbidden");
    }

    private static void requireDirector(Caller caller) {
        if (!caller.director()) throw new AccessDeniedException("err.forbidden");
    }
}
