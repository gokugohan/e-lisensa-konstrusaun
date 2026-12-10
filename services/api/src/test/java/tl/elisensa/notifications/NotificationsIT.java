package tl.elisensa.notifications;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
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
import tl.elisensa.applications.ApplicationDtos.CompletenessDecision;
import tl.elisensa.applications.ApplicationDtos.CreateApplication;
import tl.elisensa.applications.ApplicationDtos.InspectionResult;
import tl.elisensa.applications.ApplicationDtos.InspectionSchedule;
import tl.elisensa.applications.ApplicationDtos.LicenceDecision;
import tl.elisensa.applications.ApplicationDtos.PreliminaryDecision;
import tl.elisensa.applications.ApplicationService;
import tl.elisensa.applications.LicenceStageService;
import tl.elisensa.applications.WorksService;
import tl.elisensa.calendar.CalendarService;
import tl.elisensa.clock.ClockKind;
import tl.elisensa.consultation.ConsultationBody;
import tl.elisensa.consultation.ConsultationService;
import tl.elisensa.fees.FeeService;
import tl.elisensa.rules.RuleSet;
import tl.elisensa.rules.RulesService;
import tl.elisensa.security.Caller;
import tl.elisensa.support.MovableClock;
import tl.elisensa.support.TestFiles;

/**
 * Sprint 8: works-period extension (DL 9/2022 art. 30; question 15 for MOP) and notifications (owner's choice: in the
 * app + outbox): deadline alerts at 75%, 90% and overdue to whoever must act (project rule 2), and case notices.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestFiles.class, NotificationsIT.Clocks.class, tl.elisensa.support.Postgres.class})
class NotificationsIT {


    @TestConfiguration
    static class Clocks {
        @Bean @Primary MovableClock testClock() { return new MovableClock(); }
    }

    static final Caller ANA = Caller.applicant("sub-ana");
    static final Caller BRUNO = Caller.applicant("sub-bruno");
    static final Caller TINA = Caller.technician("sub-tina");
    static final Caller DG = Caller.director("sub-dg");
    static final Caller LENA = Caller.legalAdmin("sub-lena");
    static final Caller FIRE_OFFICER = Caller.body("sub-fire", "FIRE");

    @Autowired ApplicationService applications;
    @Autowired LicenceStageService stage;
    @Autowired WorksService works;
    @Autowired FeeService fees;
    @Autowired ConsultationService consultations;
    @Autowired NotificationService notifications;
    @Autowired RulesService rules;
    @Autowired CalendarService calendar;
    @Autowired TestFiles.Docs docs;
    @Autowired MovableClock clock;
    @Autowired MockMvc mvc;

    @BeforeEach
    void reset() {
        clock.setDate("2026-11-03");
    }

    private UUID submitted() {
        UUID id = applications.createDraft(new CreateApplication("Ana Maria Ximenes", "BI-0061 4420", "DIL-CRR-04117",
                "extension", "residential", 2, new BigDecimal("150"), new BigDecimal("40000"), null,
                true, false, false, false, true, true, 12), ANA).id();
        docs.complete(id, ANA, 1);
        applications.submit(id, null, ANA);
        return id;
    }

    private UUID inWorks() {
        UUID id = submitted();
        applications.decideCompleteness(id, new CompletenessDecision("COMPLETE", "OK"), TINA);
        applications.decidePreliminary(id, new PreliminaryDecision("APPROVE", "OK"), TINA);
        docs.complete(id, ANA, 2);
        stage.submitTechnicalDesigns(id, ANA);
        stage.proposeLicence(id, new LicenceDecision("APPROVE", "OK"), TINA);
        stage.decideLicence(id, new LicenceDecision("APPROVE", "OK"), DG);
        docs.complete(id, ANA, 3);
        fees.declarePaid(id, ANA);
        fees.decidePayment(id, true, null, TINA);
        stage.issueLicence(id, TINA);
        works.start(id, ANA);
        return id;
    }

    private List<String> keys(Caller c, UUID applicationId) {
        return notifications.inbox(c).stream().filter(n -> applicationId.equals(n.applicationId()))
                .map(NotificationService.NotificationView::messageKey).toList();
    }

    @Test
    void art30_oneExtensionOfTheWorksPeriod_atMostHalf_keptAfterInspectionCorrections() {
        UUID id = inWorks(); // 12 months stated
        assertThatThrownBy(() -> works.requestExtension(id, " ", ANA)).hasMessage("err.reasonRequired");
        assertThatThrownBy(() -> works.requestExtension(id, "Rain", BRUNO)).isInstanceOf(NoSuchElementException.class);
        works.requestExtension(id, "Rainy season stopped the roof", ANA);
        assertThatThrownBy(() -> works.requestExtension(id, "Again", ANA)).hasMessage("err.extensionAlreadyRequested");

        assertThatThrownBy(() -> works.decideExtension(id, true, 7, null, TINA)).hasMessage("err.worksExtensionLength");
        assertThatThrownBy(() -> works.decideExtension(id, true, 3, null, DG)).isInstanceOf(AccessDeniedException.class);
        var v = works.decideExtension(id, true, 6, null, TINA);
        assertThat(v.clock().kind()).isEqualTo(ClockKind.WORKS_PERIOD);
        assertThat(v.clock().limit()).isEqualTo(18);
        assertThat(v.works().extension().granted()).isTrue();
        assertThat(keys(ANA, id)).contains("notif.extensionGranted");

        // inspection with corrections restarts the works-period clock: the extension stays
        docs.complete(id, ANA, 4);
        works.requestInspection(id, ANA);
        LocalDate date = calendar.addWorkingDays(LocalDate.of(2026, 11, 3), 15);
        works.schedule(id, new InspectionSchedule(date, "Eng. T. (MOP)"), TINA);
        assertThat(keys(ANA, id)).contains("notif.inspectionScheduled"); // art. 38: the holder hears the date
        clock.setDate(date.toString());
        v = works.record(id, new InspectionResult("CORRECTIONS", "Handrail missing"), TINA);
        assertThat(v.clock().limit()).isEqualTo(18);
    }

    @Test
    void q15_art30_theDirectorGeneralCanBeTheOneWhoGrantsTheWorksExtension() {
        RuleSet r = rules.current();
        rules.change(new RuleSet(r.consultedBodies(), r.opinionsBeforeDecision(), r.bindingBodies(), r.extensionGrantedBy(),
                r.extensionMaxMonths(), r.licenceClockFrom(), r.siteNoticeHolder(), r.defaultWorksMonths(), r.maxWorksMonths(),
                r.lapseDeclaredBy(), r.inspectionCommittee(), r.simplifiedSkipsPrelim(), r.opinionSilence(), r.lateDesigns(),
                r.archiveNoticeDays(), RuleSet.Decider.DIRECTOR, r.enforcementDecidedBy(), r.enforcementWorkingDays()), "MOP letter, question 15", LENA);
        try {
            UUID id = inWorks();
            works.requestExtension(id, "Supplier late", ANA);
            assertThatThrownBy(() -> works.decideExtension(id, false, null, "No", TINA)).isInstanceOf(AccessDeniedException.class);
            assertThat(works.decideExtension(id, false, null, "Delay is the contractor's", DG).works().extension().granted())
                    .isFalse();
            assertThat(keys(ANA, id)).contains("notif.extensionRefused");
        } finally {
            rules.change(r, "back to the defaults", LENA);
        }
    }

    @Test
    void rule2_alertsAt75And90PercentAndOverdue_onceEach_toWhoeverMustAct() {
        UUID id = submitted(); // completeness check: 30 working days, MOP acts
        var cal = calendar.calendar();
        clock.setDate(cal.addWorkingDays(LocalDate.of(2026, 11, 3), 23).toString()); // 23/30 used = 77%
        notifications.sweepDeadlines();
        notifications.sweepDeadlines(); // the same level is not sent twice
        assertThat(keys(TINA, id)).containsExactly("notif.deadline75");
        assertThat(keys(ANA, id)).isEmpty();               // the applicant does not act on this clock
        var n = notifications.inbox(TINA).stream().filter(x -> id.equals(x.applicationId())).findFirst().orElseThrow();
        assertThat(n.params()).containsEntry("kind", "COMPLETENESS_CHECK").containsKey("ref").containsKey("due")
                .doesNotContainValue("Ana Maria Ximenes"); // no personal data in a notice (rule 6)

        clock.setDate(cal.addWorkingDays(LocalDate.of(2026, 11, 3), 28).toString());
        notifications.sweepDeadlines();
        clock.setDate(cal.addWorkingDays(LocalDate.of(2026, 11, 3), 31).toString());
        notifications.sweepDeadlines();
        assertThat(keys(TINA, id)).containsExactlyInAnyOrder("notif.deadline75", "notif.deadline90", "notif.overdue");

        // a body's opinion clock alerts that body's inbox only
        applications.decideCompleteness(id, new CompletenessDecision("COMPLETE", "OK"), TINA);
        consultations.send(id, Set.of(ConsultationBody.FIRE), TINA);
        clock.setDate(cal.addWorkingDays(calendar.calendar().addWorkingDays(LocalDate.of(2026, 11, 3), 31), 31).toString());
        notifications.sweepDeadlines();
        assertThat(keys(FIRE_OFFICER, id)).contains("notif.overdue");
        assertThat(keys(Caller.body("sub-anla", "ANLA"), id)).isEmpty();
    }

    @Test
    void aNoticeCanBeMarkedReadOnlyByItsRecipients() throws Exception {
        UUID id = submitted();
        clock.setDate(calendar.addWorkingDays(LocalDate.of(2026, 11, 3), 31).toString());
        notifications.sweepDeadlines();
        var n = notifications.inbox(TINA).stream().filter(x -> id.equals(x.applicationId())).findFirst().orElseThrow();
        assertThatThrownBy(() -> notifications.markRead(n.id(), ANA)).isInstanceOf(NoSuchElementException.class);
        Caller other = Caller.technician("sub-other-technician");
        assertThat(notifications.markRead(n.id(), other).read()).isTrue();
        // a shared inbox is read per person: the other technician's reading does not mark it read for Tina
        assertThat(notifications.inbox(TINA).stream().filter(x -> x.id().equals(n.id())).findFirst().orElseThrow().read()).isFalse();
        assertThat(notifications.inbox(other).stream().filter(x -> x.id().equals(n.id())).findFirst().orElseThrow().read()).isTrue();

        mvc.perform(get("/api/notifications").with(oidcLogin().idToken(t -> t.subject("sub-lena"))
                .authorities(new SimpleGrantedAuthority("ROLE_legal-admin")))).andExpect(status().isOk());
        mvc.perform(get("/api/notifications")).andExpect(status().isUnauthorized());
    }
}
