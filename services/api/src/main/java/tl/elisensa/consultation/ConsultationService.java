package tl.elisensa.consultation;

import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tl.elisensa.applications.Application;
import tl.elisensa.applications.ApplicationRepository;
import tl.elisensa.applications.ApplicationStatus;
import tl.elisensa.audit.AuditService;
import tl.elisensa.clock.ClockState;
import tl.elisensa.clock.LegalClockService;
import tl.elisensa.consultation.ConsultationDtos.BodyConsultationView;
import tl.elisensa.consultation.ConsultationDtos.ConsultationView;
import tl.elisensa.security.Caller;

/**
 * External opinions, DL 9/2022 art. 15. MOP sends the application to the bodies; each body has its own
 * 30-working-day clock (art. 15(3)) and answers through its own login. A body sees only its own requests.
 * Silence after 30 days is flagged as overdue and nothing more: no legal effect is assumed until MOP confirms.
 */
@Service
public class ConsultationService {

    private static final String ART_15 = "DL 9/2022, art. 15.º(3)";

    private final ConsultationRepository consultations;
    private final ApplicationRepository applications;
    private final tl.elisensa.rules.RulesService rules;
    private final tl.elisensa.applications.ApplicationService cases;
    private final LegalClockService clocks;
    private final AuditService audit;

    public ConsultationService(ConsultationRepository consultations, ApplicationRepository applications,
                               LegalClockService clocks, AuditService audit,
                               tl.elisensa.rules.RulesService rules, tl.elisensa.applications.ApplicationService cases) {
        this.rules = rules;
        this.cases = cases;
        this.consultations = consultations;
        this.applications = applications;
        this.clocks = clocks;
        this.audit = audit;
    }

    // ---- MOP technician ----------------------------------------------------------------------

    /** Sends the application to the chosen bodies; a body already consulted is not asked twice. */
    @Transactional
    public List<ConsultationView> send(UUID applicationId, Set<ConsultationBody> bodies, Caller caller) {
        requireTechnician(caller);
        Application a = application(applicationId);
        if (!open(a)) throw new IllegalStateException("err.notInConsultations");
        var allowed = rules.at(a.getRulesVersion()).consultedBodies(); // Q2, art. 15(3)
        if (bodies.stream().anyMatch(b -> !allowed.contains(b.name()))) throw new IllegalArgumentException("err.bodyNotConsulted");
        Set<ConsultationBody> already = consultations.findByApplicationIdOrderBySentOnAscBodyAsc(applicationId)
                .stream().map(Consultation::getBody)
                .collect(Collectors.toCollection(() -> EnumSet.noneOf(ConsultationBody.class)));
        LocalDate today = clocks.today();
        Set<ConsultationBody> added = EnumSet.noneOf(ConsultationBody.class);
        for (ConsultationBody b : bodies) {
            if (already.contains(b)) continue;
            consultations.save(new Consultation(applicationId, b, today));
            clocks.startConsultation(applicationId, b.name(), today);
            added.add(b);
        }
        if (!added.isEmpty()) {
            audit.record(applicationId, caller.actor(), "ev.consultationsSent",
                    added.stream().map(Enum::name).sorted().collect(Collectors.joining(", ")), ART_15);
        }
        return forApplication(applicationId, caller);
    }

    @Transactional(readOnly = true)
    public List<ConsultationView> forApplication(UUID applicationId, Caller caller) {
        requireTechnician(caller);
        application(applicationId);
        return consultations.findByApplicationIdOrderBySentOnAscBodyAsc(applicationId).stream()
                .map(c -> new ConsultationView(c.getId(), c.getBody(), c.getSentOn(), c.getAnsweredOn(),
                        c.getResult(), c.getNote(), clock(c), c.isTacit()))
                .toList();
    }

    /**
     * The applicant's view of the opinions on their own case (art. 15; transparency): body, result, reasons and dates,
     * never who answered. Staff see the full officer view instead.
     */
    @Transactional(readOnly = true)
    public List<ConsultationView> forApplicant(UUID applicationId, Caller caller) {
        Application a = application(applicationId);
        if (!caller.subject().equals(a.getOwnerSubject())) throw new java.util.NoSuchElementException("err.applicationNotFound");
        return consultations.findByApplicationIdOrderBySentOnAscBodyAsc(applicationId).stream()
                .map(c -> new ConsultationView(c.getId(), c.getBody(), c.getSentOn(), c.getAnsweredOn(),
                        c.getResult(), c.getNote(), clock(c), c.isTacit()))
                .toList();
    }

    // ---- External body -----------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<BodyConsultationView> forBody(Caller caller) {
        Set<ConsultationBody> mine = myBodies(caller);
        if (mine.isEmpty()) throw new AccessDeniedException("err.forbidden");
        return consultations.findByBodyInOrderBySentOnAsc(mine).stream().map(this::bodyView).toList();
    }

    @Transactional(readOnly = true)
    public BodyConsultationView getForBody(UUID id, Caller caller) {
        return bodyView(mine(id, caller));
    }

    /** The body's answer. Anything but a favourable opinion needs written reasons (R17). */
    @Transactional
    public BodyConsultationView answer(UUID id, Opinion result, String note, Caller caller) {
        Consultation c = mine(id, caller);
        if (c.isAnswered()) throw new IllegalStateException("err.consultationAnswered");
        Application a = application(c.getApplicationId());
        if (!open(a)) throw new IllegalStateException("err.consultationClosed");
        boolean hasNote = note != null && !note.isBlank();
        if (result != Opinion.FAVOURABLE && !hasNote) throw new IllegalArgumentException("err.reasonRequired");
        c.answer(result, hasNote ? note.strip() : null, caller.subject(), clocks.today());
        clocks.stopConsultation(c.getApplicationId(), c.getBody().name());
        audit.record(c.getApplicationId(), caller.actor(), "ev.consultationAnswered",
                c.getBody() + ": " + result + (hasNote ? " - " + note.strip() : ""), ART_15);
        afterAnswer(a); // Q3 WAIT: the last overdue opinion is in, MOP's clock runs again
        return bodyView(c);
    }

    /**
     * Q3, art. 15: the daily sweep for one case. Overdue opinions (30 working days) are, as the case's settings say,
     * only flagged (nothing to do), recorded as tacitly favourable, or make MOP wait with its clock paused.
     */
    @Transactional
    public void sweep(UUID applicationId) {
        Application a = application(applicationId);
        if (!open(a)) return;
        var silence = rules.at(a.getRulesVersion()).opinionSilence();
        List<Consultation> overdue = consultations.findByApplicationIdOrderBySentOnAscBodyAsc(applicationId).stream()
                .filter(c -> !c.isAnswered() && clock(c) != null && clock(c).overdue()).toList();
        if (overdue.isEmpty()) return;
        switch (silence) {
            case FLAG -> { }
            case FAVOURABLE -> overdue.forEach(c -> {
                c.answerTacitly(clocks.today());
                clocks.stopConsultation(applicationId, c.getBody().name());
                audit.record(applicationId, "system", "ev.tacitOpinion", c.getBody().name(), ART_15);
            });
            case WAIT -> cases.pauseForOpinions(a);
        }
    }

    /** Cases whose opinions may be open (the sweep visits only these). */
    @Transactional(readOnly = true)
    public List<UUID> casesWithOpenOpinions() {
        return consultations.findByAnsweredOnIsNull().stream().map(Consultation::getApplicationId).distinct().toList();
    }

    private void afterAnswer(Application a) {
        if (rules.at(a.getRulesVersion()).opinionSilence() != tl.elisensa.rules.RuleSet.OpinionSilence.WAIT) return;
        boolean stillOverdue = consultations.findByApplicationIdOrderBySentOnAscBodyAsc(a.getId()).stream()
                .anyMatch(c -> !c.isAnswered() && clock(c) != null && clock(c).overdue());
        if (!stillOverdue) cases.resumeAfterOpinions(a);
    }

    /** Opinions can be asked and given: during consultations, or in the licence stage of a direct case (Q1, art. 11). */
    private boolean open(Application a) {
        return a.getStatus() == ApplicationStatus.CONSULTATIONS
                || (a.getStatus() == ApplicationStatus.TECH_REVIEW && cases.direct(a));
    }

    /** The application of a consultation addressed to one of the caller's bodies; otherwise not found. */
    @Transactional(readOnly = true)
    public UUID applicationOfMine(UUID consultationId, Caller caller) {
        return mine(consultationId, caller).getApplicationId();
    }

    // ---- helpers -----------------------------------------------------------------------------

    /** A consultation addressed to one of the caller's bodies; any other looks like it does not exist. */
    private Consultation mine(UUID id, Caller caller) {
        Consultation c = consultations.findById(id)
                .orElseThrow(() -> new NoSuchElementException("err.consultationNotFound"));
        if (!myBodies(caller).contains(c.getBody())) throw new NoSuchElementException("err.consultationNotFound");
        return c;
    }

    private static Set<ConsultationBody> myBodies(Caller caller) {
        Set<ConsultationBody> out = EnumSet.noneOf(ConsultationBody.class);
        for (String code : caller.bodies()) {
            try {
                out.add(ConsultationBody.valueOf(code));
            } catch (IllegalArgumentException unknownBody) {
                // a realm role for a body this version does not know: ignore it
            }
        }
        return out;
    }

    private BodyConsultationView bodyView(Consultation c) {
        Application a = application(c.getApplicationId());
        return new BodyConsultationView(c.getId(), c.getBody(), a.getReference(), a.getParcelCadastralId(),
                a.getWorkType(), a.getBuildingUse(), a.getFloors(), a.getGrossAreaM2(), a.getDescription(),
                c.getSentOn(), c.getAnsweredOn(), c.getResult(), c.getNote(), clock(c));
    }

    private ClockState clock(Consultation c) {
        return c.isAnswered() ? null : clocks.consultationState(c.getApplicationId(), c.getBody().name()).orElse(null);
    }

    private Application application(UUID id) {
        return applications.findById(id).orElseThrow(() -> new NoSuchElementException("err.applicationNotFound"));
    }

    private static void requireTechnician(Caller caller) {
        if (!caller.technician()) throw new AccessDeniedException("err.forbidden");
    }
}
