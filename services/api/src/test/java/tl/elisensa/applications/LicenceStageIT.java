package tl.elisensa.applications;

import org.springframework.context.annotation.Import;
import tl.elisensa.support.TestFiles;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.flowable.engine.ManagementService;
import org.flowable.job.api.Job;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.security.access.AccessDeniedException;
import tl.elisensa.applications.ApplicationDtos.ApplicationView;
import tl.elisensa.applications.ApplicationDtos.CompletenessDecision;
import tl.elisensa.applications.ApplicationDtos.CreateApplication;
import tl.elisensa.applications.ApplicationDtos.ExtensionDecision;
import tl.elisensa.applications.ApplicationDtos.LicenceDecision;
import tl.elisensa.applications.ApplicationDtos.PreliminaryDecision;
import tl.elisensa.clock.ClockKind;
import tl.elisensa.security.Caller;
import tl.elisensa.support.MovableClock;

/** Sprint 3: technical designs (DL 9/2022 art. 16) and the licence decision (arts. 20-22). Docker required. */
@SpringBootTest
@Import({TestFiles.class, tl.elisensa.support.Postgres.class})
class LicenceStageIT {


    @TestConfiguration
    static class Clocks {
        @Bean @Primary MovableClock testClock() { return new MovableClock(); }
    }

    static final Caller ANA = Caller.applicant("sub-ana");
    static final Caller BRUNO = Caller.applicant("sub-bruno");
    static final Caller TINA = Caller.technician("sub-tina");
    static final Caller DG = Caller.director("sub-dg");

    @Autowired ApplicationService applications;
    @Autowired TestFiles.Docs docs;
    @Autowired LicenceStageService stage;
    @Autowired ManagementService management;
    @Autowired MovableClock clock;

    @BeforeEach
    void today() {
        clock.setDate("2026-11-03");
    }

    /** Preliminary design approved: the 6-month technical-designs clock (art. 16(1)) is running. */
    private UUID prelimApproved() {
        CreateApplication facts = new CreateApplication("Ana Maria Ximenes", "BI-0061 4420", "DIL-CRR-04117",
                "extension", "residential", 2, new BigDecimal("150"), new BigDecimal("40000"), null,
                true, false, false, false);
        UUID id = applications.createDraft(facts, ANA).id();
        docs.complete(id, ANA, 1);
        applications.submit(id, facts, ANA);
        applications.decideCompleteness(id, new CompletenessDecision("COMPLETE", "OK"), TINA);
        ApplicationView v = applications.decidePreliminary(id, new PreliminaryDecision("APPROVE", "OK"), TINA);
        assertThat(v.clock().kind()).isEqualTo(ClockKind.TECHNICAL_DESIGNS);
        return id;
    }

    private UUID inTechReview() {
        UUID id = prelimApproved();
        docs.complete(id, ANA, 2); // art. 17
        stage.submitTechnicalDesigns(id, ANA);
        return id;
    }

    private Job timer(UUID id, String elementId) {
        String pid = applications.get(id).getProcessInstanceId();
        return management.createTimerJobQuery().processInstanceId(pid).list().stream()
                .filter(j -> elementId.equals(j.getElementId())).findFirst().orElseThrow();
    }

    private static LocalDate day(Job j) {
        return LocalDate.ofInstant(j.getDuedate().toInstant(), ZoneId.systemDefault());
    }

    @Test
    void art16_1_technicalDesignsStartThe120WorkingDayLicenceClock() {
        UUID id = prelimApproved();
        assertThatThrownBy(() -> stage.submitTechnicalDesigns(id, BRUNO)).isInstanceOf(NoSuchElementException.class);

        docs.complete(id, ANA, 2);
        ApplicationView v = stage.submitTechnicalDesigns(id, ANA);

        assertThat(v.status()).isEqualTo(ApplicationStatus.TECH_REVIEW);
        assertThat(v.clock().kind()).isEqualTo(ClockKind.LICENCE_DECISION);
        assertThat(v.clock().limit()).isEqualTo(120);
        assertThat(v.clock().owner()).isEqualTo(ClockKind.Owner.ADMINISTRATION);
        // The tacit-refusal timer is set on the clock's due date (working days, holidays excluded).
        assertThat(day(timer(id, "tacitRefusalDue"))).isEqualTo(v.clock().due());
    }

    @Test
    void art16_1_extensionOnce_grantedByTechnician_movesTheDeadlineAndItsTimer() {
        UUID id = prelimApproved();
        LocalDate before = applications.find(id, ANA).clock().due();
        assertThat(day(timer(id, "techDesignsDue"))).isEqualTo(before);

        ApplicationView asked = stage.requestExtension(id, "Structural engineer ill", ANA);
        assertThat(asked.extension().reason()).isEqualTo("Structural engineer ill");
        assertThatThrownBy(() -> stage.requestExtension(id, "again", ANA))
                .isInstanceOf(IllegalStateException.class).hasMessage("err.extensionAlreadyRequested");
        assertThatThrownBy(() -> stage.decideExtension(id, new ExtensionDecision(true, 3, null), ANA))
                .isInstanceOf(AccessDeniedException.class);
        // Maximum length is configuration (illustrative 6 months until MOP confirms).
        assertThatThrownBy(() -> stage.decideExtension(id, new ExtensionDecision(true, 7, null), TINA))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("err.extensionLength");

        ApplicationView granted = stage.decideExtension(id, new ExtensionDecision(true, 3, "Justified"), TINA);

        assertThat(granted.clock().limit()).isEqualTo(9);
        assertThat(granted.clock().due()).isEqualTo(before.plusMonths(3));
        assertThat(granted.extension().granted()).isTrue();
        assertThat(day(timer(id, "techDesignsDue"))).isEqualTo(before.plusMonths(3));
        assertThat(granted.timeline()).extracting("eventKey").contains("ev.extensionRequested", "ev.extensionGranted");
        assertThatThrownBy(() -> stage.decideExtension(id, new ExtensionDecision(true, 1, null), TINA))
                .isInstanceOf(IllegalStateException.class).hasMessage("err.extensionDecided");
    }

    @Test
    void art16_1_refusingTheExtensionNeedsReasons_andLeavesTheDeadline() {
        UUID id = prelimApproved();
        LocalDate before = applications.find(id, ANA).clock().due();
        stage.requestExtension(id, "Need more time", ANA);
        assertThatThrownBy(() -> stage.decideExtension(id, new ExtensionDecision(false, null, " "), TINA))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("err.reasonRequired");

        ApplicationView v = stage.decideExtension(id, new ExtensionDecision(false, null, "No grounds given"), TINA);
        assertThat(v.extension().granted()).isFalse();
        assertThat(v.clock().due()).isEqualTo(before);
    }

    @Test
    void art20_technicianProposes_directorGeneralDecides() {
        UUID id = inTechReview();
        assertThatThrownBy(() -> stage.decideLicence(id, new LicenceDecision("APPROVE", null), TINA))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> stage.proposeLicence(id, new LicenceDecision("APPROVE", null), DG))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> stage.decideLicence(id, new LicenceDecision("APPROVE", null), DG))
                .isInstanceOf(IllegalStateException.class).hasMessage("err.noSuchStep.licenceDecision");

        ApplicationView proposed = stage.proposeLicence(id, new LicenceDecision("APPROVE", "Designs comply"), TINA);
        assertThat(proposed.status()).isEqualTo(ApplicationStatus.TECH_REVIEW);
        String ref = proposed.reference();
        assertThat(stage.directorQueue(DG)).extracting("reference").contains(ref);
        assertThat(applications.find(id, DG).reference()).isEqualTo(ref); // the DG can read the case

        ApplicationView approved = stage.decideLicence(id, new LicenceDecision("APPROVE", "Approved with conditions"), DG);

        assertThat(approved.status()).isEqualTo(ApplicationStatus.LICENCE_APPROVED);
        assertThat(approved.clock().kind()).isEqualTo(ClockKind.COLLECT_LICENCE); // art. 21(3): 12 months
        assertThat(approved.clock().limit()).isEqualTo(12);
        assertThat(approved.timeline()).extracting("eventKey")
                .contains("ev.techSubmitted", "ev.licenceProposed.APPROVE", "ev.licenceApproved");
        assertThat(approved.timeline()).filteredOn(e -> e.eventKey().equals("ev.licenceApproved"))
                .extracting("actor").containsExactly("director");
        assertThat(stage.directorQueue(DG)).extracting("reference").doesNotContain(ref);
    }

    @Test
    void art20_refusalNeedsWrittenReasons() {
        UUID id = inTechReview();
        assertThatThrownBy(() -> stage.proposeLicence(id, new LicenceDecision("REFUSE", ""), TINA))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("err.reasonRequired");
        stage.proposeLicence(id, new LicenceDecision("REFUSE", "Structure does not meet the code"), TINA);
        assertThatThrownBy(() -> stage.decideLicence(id, new LicenceDecision("REFUSE", null), DG))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("err.reasonRequired");

        ApplicationView v = stage.decideLicence(id, new LicenceDecision("REFUSE", "Structure does not meet the code"), DG);
        assertThat(v.status()).isEqualTo(ApplicationStatus.REFUSED);
        assertThat(v.clock()).isNull();
    }

    @Test
    void art22_6_noDecisionWithin120WorkingDays_isATacitRefusal() throws InterruptedException {
        UUID id = inTechReview();
        stage.proposeLicence(id, new LicenceDecision("APPROVE", "OK"), TINA); // waiting for the DG, who stays silent

        Job due = timer(id, "tacitRefusalDue");
        // As if the 120th working day had passed: the engine's async executor runs it, as in production.
        // (Running it here as well would race that executor.)
        management.moveTimerToExecutableJob(due.getId());
        for (int i = 0; i < 75 && applications.find(id, TINA).status() != ApplicationStatus.REFUSED; i++) {
            Thread.sleep(200);
        }

        ApplicationView v = applications.find(id, ANA);
        assertThat(v.status()).isEqualTo(ApplicationStatus.REFUSED);
        assertThat(v.clock()).isNull();
        assertThat(v.timeline()).filteredOn(e -> e.eventKey().equals("ev.tacitRefusal"))
                .extracting("article").containsExactly("DL 9/2022, art. 22.º(6)-(7)");
        // The decision task is gone: the Director-General can no longer decide.
        assertThatThrownBy(() -> stage.decideLicence(id, new LicenceDecision("APPROVE", null), DG))
                .isInstanceOf(IllegalStateException.class);
    }
}
