package tl.elisensa.enforcement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.flowable.cmmn.api.CmmnManagementService;
import org.flowable.cmmn.api.CmmnRuntimeService;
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
import tl.elisensa.applications.ApplicationDtos.CreateApplication;
import tl.elisensa.applications.ApplicationService;
import tl.elisensa.calendar.CalendarService;
import tl.elisensa.enforcement.EnforcementCase.Measure;
import tl.elisensa.enforcement.EnforcementCase.Status;
import tl.elisensa.notifications.NotificationService;
import tl.elisensa.rules.RuleSet;
import tl.elisensa.rules.RulesService;
import tl.elisensa.security.Caller;
import tl.elisensa.support.MovableClock;
import tl.elisensa.support.TestFiles;

/**
 * Sprint 9: enforcement (Law 1/2025 arts. 4, 5(3), 7, 13) as a CMMN case, and fines (DL 9/2022 art. 46).
 * Docker required.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestFiles.class, EnforcementIT.Clocks.class, tl.elisensa.support.Postgres.class})
class EnforcementIT {


    @TestConfiguration
    static class Clocks {
        @Bean @Primary MovableClock testClock() { return new MovableClock(); }
    }

    static final Caller ANA = Caller.applicant("sub-ana");
    static final Caller TINA = Caller.technician("sub-tina");
    static final Caller HEAD = Caller.headOfService("sub-head");
    static final Caller DG = Caller.director("sub-dg");
    static final Caller LENA = Caller.legalAdmin("sub-lena");

    @Autowired EnforcementService enforcement;
    @Autowired StopOrderNotice notice;
    @Autowired ApplicationService applications;
    @Autowired NotificationService notifications;
    @Autowired RulesService rules;
    @Autowired CalendarService calendar;
    @Autowired CmmnRuntimeService cmmn;
    @Autowired CmmnManagementService cmmnManagement;
    @Autowired MovableClock clock;
    @Autowired MockMvc mvc;

    @BeforeEach
    void reset() {
        clock.setDate("2026-11-03");
    }

    private EnforcementService.CaseView open(String licenceReference) {
        return enforcement.open("DIL-DAL-03044", "Bairro Pite, Díli", Offence.NOT_AS_APPROVED,
                "Second floor not in the approved design", licenceReference, TINA);
    }

    private boolean caseRunning(EnforcementService.CaseView v) {
        return cmmn.createCaseInstanceQuery().caseInstanceBusinessKey(v.reference()).count() > 0;
    }

    @Test
    void law1_2025_stopOrder_confirmed_decidedToLegalise_linked_andClosed() {
        String licence = applications.createDraft(new CreateApplication("Ana Maria Ximenes", "BI-0061 4420", "DIL-DAL-03044",
                "extension", "residential", 2, new BigDecimal("150"), new BigDecimal("40000"), null,
                true, false, false, false), ANA).reference();
        assertThatThrownBy(() -> enforcement.open("DIL-DAL-03044", "x", Offence.NO_LICENCE, "x", null, ANA))
                .isInstanceOf(AccessDeniedException.class);

        // art. 4: the stop order; art. 5(3): 7 working days to confirm
        var v = open(licence);
        assertThat(v.reference()).matches("EMB-\\d{4}-\\d{4}");
        assertThat(v.status()).isEqualTo(Status.STOP_ORDERED);
        assertThat(v.confirmDueOn()).isEqualTo(calendar.addWorkingDays(LocalDate.of(2026, 11, 3), 7));
        assertThat(v.applicationReference()).isEqualTo(licence);
        assertThat(notifications.inbox(HEAD)).extracting("messageKey").contains("notif.stopOrderToConfirm");
        assertThat(notifications.inbox(ANA)).extracting("messageKey").contains("notif.stopOrder"); // the holder hears it

        UUID id = v.id();
        assertThatThrownBy(() -> enforcement.confirm(id, TINA)).isInstanceOf(AccessDeniedException.class);
        v = enforcement.confirm(id, HEAD);
        assertThat(v.status()).isEqualTo(Status.CONFIRMED);
        assertThat(v.decisionDueOn()).isEqualTo(LocalDate.of(2027, 2, 3)); // art. 7: 3 months
        assertThat(cmmnManagement.createTimerJobQuery().caseInstanceId(enforcement.get(id).getCaseInstanceId()).count())
                .isZero(); // confirmed in time: the lapse timer is gone
        assertThat(notifications.inbox(HEAD)).extracting("messageKey").contains("notif.measureToDecide");

        // art. 7(1): the same top official decides (legal setting 17); reasons and a deadline in the future
        assertThatThrownBy(() -> enforcement.decide(id, Measure.LEGALISE, "Can be legalised", LocalDate.of(2027, 3, 1), DG))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> enforcement.decide(id, Measure.LEGALISE, " ", LocalDate.of(2027, 3, 1), HEAD))
                .hasMessage("err.reasonRequired");
        assertThatThrownBy(() -> enforcement.decide(id, Measure.LEGALISE, "OK", LocalDate.of(2026, 11, 1), HEAD))
                .hasMessage("err.enf.deadline");
        v = enforcement.decide(id, Measure.LEGALISE, "The extra floor meets the plan; legalise", LocalDate.of(2027, 3, 1), HEAD);
        assertThat(v.status()).isEqualTo(Status.DECIDED);

        // art. 13: closing a legalisation needs the legalisation application
        assertThatThrownBy(() -> enforcement.close(id, "Done", TINA)).hasMessage("err.enf.legalisationMissing");
        enforcement.linkLegalisation(id, licence, TINA);
        v = enforcement.close(id, "Legalisation application received", TINA);
        assertThat(v.status()).isEqualTo(Status.CLOSED);
        assertThat(v.legalisationReference()).isEqualTo(licence);
        assertThat(caseRunning(v)).isFalse();
        assertThat(v.timeline()).extracting("eventKey").containsExactly("enf.ev.stopOrdered", "enf.ev.confirmed",
                "enf.ev.decided.LEGALISE", "enf.ev.legalisationLinked", "enf.ev.closed");
    }

    @Test
    void law1_2025_art5_3_notConfirmedWithin7WorkingDays_theStopOrderLapses() throws Exception {
        var v = open(null);
        var timer = cmmnManagement.createTimerJobQuery().caseInstanceId(enforcement.get(v.id()).getCaseInstanceId()).singleResult();
        cmmnManagement.moveTimerToExecutableJob(timer.getId()); // as if the 7 working days had passed
        for (int i = 0; i < 75 && enforcement.find(v.id(), TINA).status() != Status.LAPSED; i++) Thread.sleep(200);

        var lapsed = enforcement.find(v.id(), TINA);
        assertThat(lapsed.status()).isEqualTo(Status.LAPSED);
        assertThat(lapsed.timeline()).extracting("eventKey", "actor")
                .contains(org.assertj.core.groups.Tuple.tuple("enf.ev.lapsed", "system"));
        assertThatThrownBy(() -> enforcement.confirm(v.id(), HEAD)).hasMessage("err.enf.notToConfirm");
        for (int i = 0; i < 25 && caseRunning(lapsed); i++) Thread.sleep(200);
        assertThat(caseRunning(lapsed)).isFalse();
    }

    @Test
    void dl9_2022_art46_finesWithinTheLegalRange_companiesHigher_paidOrContested() {
        UUID id = open(null).id();
        assertThatThrownBy(() -> enforcement.fine(id, Offence.NO_SITE_NOTICE_OR_LOGBOOK, false, new BigDecimal("2500"),
                "Joaquim Pereira", "No site notice", TINA)).hasMessage("err.enf.fineRange"); // 250-2,000
        assertThatThrownBy(() -> enforcement.fine(id, Offence.NO_LICENCE, true, new BigDecimal("500"),
                "Construtora Lda", "No licence", TINA)).hasMessage("err.enf.fineRange");    // company: 1,000-100,000
        assertThatThrownBy(() -> enforcement.fine(id, Offence.NO_LICENCE, false, new BigDecimal("500"),
                "Joaquim Pereira", "x", HEAD)).isInstanceOf(AccessDeniedException.class);

        var v = enforcement.fine(id, Offence.NOT_AS_APPROVED, false, new BigDecimal("1500"), "Joaquim Pereira",
                "Second floor built without approval", TINA);
        var f = v.fines().getFirst();
        assertThat(f.minUsd()).isEqualByComparingTo("250");
        assertThat(f.maxUsd()).isEqualByComparingTo("10000");
        assertThat(enforcement.finePaid(f.id(), TINA).fines().getFirst().status()).isEqualTo(Fine.Status.PAID);
        assertThatThrownBy(() -> enforcement.finePaid(f.id(), TINA)).hasMessage("err.enf.fineNotOpen");

        var g = enforcement.fine(id, Offence.NO_LICENCE, true, new BigDecimal("5000"), "Construtora Lda", "No licence", TINA)
                .fines().get(1);
        assertThat(enforcement.fineContested(g.id(), TINA).fines().get(1).status()).isEqualTo(Fine.Status.CONTESTED);
    }

    @Test
    void q17_theDirectorGeneralCanBeTheOneWhoDecides() {
        RuleSet r = rules.current();
        rules.change(new RuleSet(r.consultedBodies(), r.opinionsBeforeDecision(), r.bindingBodies(), r.extensionGrantedBy(),
                r.extensionMaxMonths(), r.licenceClockFrom(), r.siteNoticeHolder(), r.defaultWorksMonths(), r.maxWorksMonths(),
                r.lapseDeclaredBy(), r.inspectionCommittee(), r.simplifiedSkipsPrelim(), r.opinionSilence(), r.lateDesigns(),
                r.archiveNoticeDays(), r.worksExtensionGrantedBy(), RuleSet.EnforcementDecider.DIRECTOR, r.enforcementWorkingDays()),
                "MOP letter, question 17", LENA);
        try {
            UUID id = open(null).id();
            enforcement.confirm(id, HEAD);
            assertThatThrownBy(() -> enforcement.decide(id, Measure.DEMOLISH, "Public space", LocalDate.of(2027, 1, 30), HEAD))
                    .isInstanceOf(AccessDeniedException.class);
            assertThat(enforcement.decide(id, Measure.DEMOLISH, "Built on public space", LocalDate.of(2027, 1, 30), DG)
                    .decision()).isEqualTo(Measure.DEMOLISH);
        } finally {
            rules.change(r, "back to the defaults", LENA);
        }
    }

    @Test
    void theNoticeIsBilingual_specimen_withNoNames_andThePublicStatusShowsNoDescription() throws Exception {
        var v = open(null);
        enforcement.fine(v.id(), Offence.NOT_AS_APPROVED, false, new BigDecimal("1500"), "Joaquim Pereira", "x", TINA);
        String text;
        try (var pdf = Loader.loadPDF(notice.render(v.id(), TINA).content())) {
            text = new PDFTextStripper().getText(pdf);
        }
        assertThat(text).contains("AUTU EMBARGU", "AUTO DE EMBARGO", v.reference(), "DIL-DAL-03044", "art. 5.º(3)",
                "ESPÉCIME", "/stop-orders/" + v.reference()).doesNotContain("Joaquim");
        assertThat(text.indexOf("AUTU EMBARGU")).isLessThan(text.indexOf("AUTO DE EMBARGO")); // Tetum first

        mvc.perform(get("/api/public/stop-orders/" + v.reference())) // no login
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("STOP_ORDERED"))
                .andExpect(jsonPath("$.description").doesNotExist())
                .andExpect(jsonPath("$.location").doesNotExist());
        mvc.perform(get("/api/enforcement").with(oidcLogin().idToken(t -> t.subject("sub-ana"))
                .authorities(new SimpleGrantedAuthority("ROLE_applicant")))).andExpect(status().isForbidden());
    }

    // ---- Sprint 9b: embargo on licensed works, deadline alerts, fine notice ----------------------------------

    @Autowired tl.elisensa.applications.LicenceStageService stage;
    @Autowired tl.elisensa.applications.WorksService works;
    @Autowired tl.elisensa.fees.FeeService fees;
    @Autowired TestFiles.Docs docs;

    /** A licensed case with works in progress (arts. 10-30). */
    private tl.elisensa.applications.ApplicationDtos.ApplicationView inWorks() {
        UUID id = applications.createDraft(new CreateApplication("Ana Maria Ximenes", "BI-0061 4420", "DIL-DAL-03044",
                "extension", "residential", 2, new BigDecimal("150"), new BigDecimal("40000"), null,
                true, false, false, false), ANA).id();
        docs.complete(id, ANA, 1);
        applications.submit(id, null, ANA);
        applications.decideCompleteness(id, new tl.elisensa.applications.ApplicationDtos.CompletenessDecision("COMPLETE", "OK"), TINA);
        applications.decidePreliminary(id, new tl.elisensa.applications.ApplicationDtos.PreliminaryDecision("APPROVE", "OK"), TINA);
        docs.complete(id, ANA, 2);
        stage.submitTechnicalDesigns(id, ANA);
        stage.proposeLicence(id, new tl.elisensa.applications.ApplicationDtos.LicenceDecision("APPROVE", "OK"), TINA);
        stage.decideLicence(id, new tl.elisensa.applications.ApplicationDtos.LicenceDecision("APPROVE", "OK"), DG);
        docs.complete(id, ANA, 3);
        fees.declarePaid(id, ANA);
        fees.decidePayment(id, true, null, TINA);
        stage.issueLicence(id, TINA);
        return works.start(id, ANA);
    }

    @Test
    void law1_2025_art4_aStopOrderHoldsLicensedWorks_untilItLapsesOrTheCaseCloses() throws Exception {
        var app = inWorks();
        // Flowable's timers use the real clock: with the usual test date the 7-day timer is already due and the
        // background job could fire it before this test moves it by hand. Open the order "today" so it is in the future.
        clock.setDate(LocalDate.now().toString());
        var v = open(app.reference());
        var held = applications.find(app.id(), ANA);
        assertThat(held.embargoReference()).isEqualTo(v.reference());
        assertThat(held.status().name()).isEqualTo("WORKS"); // the licensing workflow is not moved
        assertThatThrownBy(() -> works.stop(app.id(), null, ANA)).hasMessage("err.embargoed");
        assertThatThrownBy(() -> works.requestInspection(app.id(), ANA)).hasMessage("err.embargoed");
        mvc.perform(get("/api/public/licences/" + held.licenceNumber())).andExpect(jsonPath("$.state").value("EMBARGOED"));

        // not confirmed in time: the order lapses and the works may go on
        var timer = cmmnManagement.createTimerJobQuery().caseInstanceId(enforcement.get(v.id()).getCaseInstanceId()).singleResult();
        cmmnManagement.moveTimerToExecutableJob(timer.getId());
        for (int i = 0; i < 75 && applications.find(app.id(), ANA).embargoReference() != null; i++) Thread.sleep(200);
        assertThat(applications.find(app.id(), ANA).embargoReference()).isNull();
        mvc.perform(get("/api/public/licences/" + held.licenceNumber())).andExpect(jsonPath("$.state").value("VALID"));
        assertThat(applications.find(app.id(), ANA).timeline()).extracting("eventKey").contains("ev.embargo", "ev.embargoLifted");

        // a second order: confirmed, decided, carried out, closed -> lifted
        var w = open(app.reference());
        enforcement.confirm(w.id(), HEAD);
        enforcement.decide(w.id(), Measure.CORRECT, "Remove the extra floor", LocalDate.of(2027, 1, 30), HEAD);
        assertThat(applications.find(app.id(), ANA).embargoReference()).isEqualTo(w.reference());
        enforcement.close(w.id(), "Extra floor removed; inspected", TINA);
        assertThat(applications.find(app.id(), ANA).embargoReference()).isNull();
        works.stop(app.id(), "Rain", ANA); // works actions are possible again
    }

    @Test
    void rule2_alertsForTheConfirmationAndTheDecisionDeadlines() {
        var v = open(null);
        var cal = calendar.calendar();
        clock.setDate(cal.addWorkingDays(LocalDate.of(2026, 11, 3), 6).toString()); // 6 of 7 working days
        enforcement.sweepDeadlines();
        enforcement.sweepDeadlines(); // once per level
        java.util.function.Function<Caller, java.util.List<String>> keys = c -> notifications.inbox(c).stream()
                .filter(n -> v.reference().equals(n.params().get("ref"))).map(NotificationService.NotificationView::messageKey).toList();
        assertThat(keys.apply(HEAD)).containsExactlyInAnyOrder("notif.stopOrderToConfirm", "notif.deadline75");
        clock.setDate(cal.addWorkingDays(LocalDate.of(2026, 11, 3), 8).toString());
        enforcement.sweepDeadlines();
        assertThat(keys.apply(HEAD)).contains("notif.overdue");

        clock.setDate("2026-11-03");
        var w = open(null);
        enforcement.confirm(w.id(), HEAD);
        clock.setDate("2027-02-10"); // past the 3 months (3 Feb 2027)
        enforcement.sweepDeadlines();
        assertThat(notifications.inbox(HEAD).stream().filter(n -> w.reference().equals(n.params().get("ref")))
                .map(NotificationService.NotificationView::messageKey).toList()).contains("notif.measureToDecide", "notif.overdue");
    }

    @Test
    void dl9_2022_art46_theFineNoticeCarriesTheAmountRangeAndPaymentReference() throws Exception {
        var v = open(null);
        var f = enforcement.fine(v.id(), Offence.NOT_AS_APPROVED, false, new BigDecimal("1500"), "Joaquim Pereira",
                "Second floor built without approval", TINA).fines().getFirst();
        assertThat(f.paymentReference()).isEqualTo("MOP-" + v.reference() + "-1");
        String text;
        try (var pdf = Loader.loadPDF(notice.fineNotice(f.id(), TINA).content())) {
            text = new PDFTextStripper().getText(pdf);
        }
        assertThat(text).contains("NOTIFIKASAUN MULTA", "NOTIFICAÇÃO DE COIMA", "Joaquim Pereira", "US$ 1,500",
                "US$ 250 - US$ 10,000", f.paymentReference(), "art. 46.º(14)", "ESPÉCIME");
        assertThatThrownBy(() -> notice.fineNotice(f.id(), ANA)).isInstanceOf(AccessDeniedException.class);
    }

    // ---- Law 1/2025 read in full: refusal to confirm (art. 5(5)) and the measures (arts. 6(3), 9-13, 16) -------

    @Test
    void law1_2025_art5_5_theTopOfficialCanRefuseToConfirm_withReasons_andTheOrderEnds() throws Exception {
        var app = inWorks();
        var v = open(app.reference());
        assertThatThrownBy(() -> enforcement.notConfirm(v.id(), " ", HEAD)).hasMessage("err.reasonRequired");
        assertThatThrownBy(() -> enforcement.notConfirm(v.id(), "x", TINA)).isInstanceOf(AccessDeniedException.class);
        var refused = enforcement.notConfirm(v.id(), "The second floor is in the approved design after all", HEAD);
        assertThat(refused.status()).isEqualTo(Status.NOT_CONFIRMED);
        assertThat(applications.find(app.id(), ANA).embargoReference()).isNull(); // the works may go on
        assertThatThrownBy(() -> enforcement.decide(v.id(), Measure.CORRECT, "x", LocalDate.of(2027, 1, 30), HEAD))
                .hasMessage("err.enf.notToDecide");
        for (int i = 0; i < 25 && caseRunning(refused); i++) Thread.sleep(200);
        assertThat(caseRunning(refused)).isFalse(); // no decision step after a refusal
    }

    @Test
    void law1_2025_arts9_10_coerciveDemolitionOnlyAfterTheDeadline_andItsCostsDueIn20Days() {
        UUID id = open(null).id();
        enforcement.confirm(id, HEAD);
        enforcement.decide(id, Measure.DEMOLISH, "Built on public space", LocalDate.of(2026, 12, 15), HEAD);
        assertThatThrownBy(() -> enforcement.orderMeasure(id, EnforcementMeasure.Kind.COERCIVE_DEMOLITION, "Not demolished",
                null, null, HEAD)).hasMessage("err.enf.demolitionNotDue"); // the offender's deadline has not passed
        clock.setDate("2026-12-16");
        var v = enforcement.orderMeasure(id, EnforcementMeasure.Kind.COERCIVE_DEMOLITION, "Not demolished by the deadline",
                null, null, HEAD);
        var m = v.measures().getFirst();
        v = enforcement.demolitionCosts(m.id(), new BigDecimal("3200"), TINA);
        assertThat(v.measures().getFirst().costsDueOn()).isEqualTo(calendar.addWorkingDays(LocalDate.of(2026, 12, 16), 20));
        assertThat(v.timeline()).extracting("article").contains("Lei 1/2025, art. 9.º", "Lei 1/2025, art. 10.º");
    }

    @Test
    void law1_2025_arts11_12_evictionWithin30Days_cessationOfUseEffective10DaysAfterNotice() throws Exception {
        UUID id = open(null).id();
        enforcement.confirm(id, HEAD);
        assertThatThrownBy(() -> enforcement.orderMeasure(id, EnforcementMeasure.Kind.CESSATION_OF_USE, "x",
                java.util.Set.of("DEMOLISH_NOW"), null, HEAD)).hasMessage("err.enf.options");
        var v = enforcement.orderMeasure(id, EnforcementMeasure.Kind.CESSATION_OF_USE, "Shop open without a use licence",
                java.util.Set.of("CUT_UTILITIES"), null, HEAD);
        assertThat(v.measures().getFirst().effectiveOn()).isEqualTo(calendar.addWorkingDays(LocalDate.of(2026, 11, 3), 10));
        v = enforcement.orderMeasure(id, EnforcementMeasure.Kind.EVICTION, "Needed to correct the works", null, null, HEAD);
        assertThat(v.measures().get(1).effectiveOn()).isEqualTo(LocalDate.of(2026, 11, 3)); // on notice
        assertThat(v.measures().get(1).dueOn()).isEqualTo(calendar.addWorkingDays(LocalDate.of(2026, 11, 3), 30));
        v = enforcement.orderMeasure(id, EnforcementMeasure.Kind.EVICTION, "Wall about to fall", java.util.Set.of("IMMINENT_RISK"),
                null, HEAD);
        assertThat(v.measures().get(2).dueOn()).isEqualTo(LocalDate.of(2026, 11, 3)); // at once (art. 11(3))
        mvc.perform(get("/api/public/stop-orders/" + v.reference())) // what is in force on site, no reasons
                .andExpect(jsonPath("$.measures[0].kind").value("CESSATION_OF_USE"))
                .andExpect(jsonPath("$.measures[0].reasons").doesNotExist());
    }

    @Test
    void law1_2025_art13_4_aTransitionalStayNeedsAllFourConditions_andAtMostFiveYears() {
        UUID id = open(null).id();
        enforcement.confirm(id, HEAD);
        var all = java.util.Set.of("BUILT_BEFORE_LAW", "SAFE", "NO_MEANS", "NO_RISK");
        assertThatThrownBy(() -> enforcement.orderMeasure(id, EnforcementMeasure.Kind.TRANSITIONAL_STAY, "Family home",
                java.util.Set.of("BUILT_BEFORE_LAW", "SAFE", "NO_MEANS"), LocalDate.of(2028, 1, 1), HEAD))
                .hasMessage("err.enf.stayConditions");
        assertThatThrownBy(() -> enforcement.orderMeasure(id, EnforcementMeasure.Kind.TRANSITIONAL_STAY, "Family home",
                all, LocalDate.of(2032, 1, 1), HEAD)).hasMessage("err.enf.stayLength"); // more than 5 years
        var v = enforcement.orderMeasure(id, EnforcementMeasure.Kind.TRANSITIONAL_STAY, "Family home, no means to move",
                all, LocalDate.of(2031, 11, 1), HEAD);
        assertThat(v.measures().getFirst().dueOn()).isEqualTo(LocalDate.of(2031, 11, 1));
    }

    @Test
    void law1_2025_art16_disobedienceIsRecorded_andSealingTheSiteIsAMeasure() {
        UUID id = open(null).id();
        enforcement.confirm(id, HEAD);
        enforcement.disobedience(id, "Works resumed on 10 Nov despite the stop order", TINA);
        var v = enforcement.orderMeasure(id, EnforcementMeasure.Kind.SITE_SEALING, "Works resumed despite the order",
                null, null, HEAD);
        assertThat(v.timeline()).extracting("eventKey").contains("enf.ev.disobedience", "enf.ev.measure.SITE_SEALING");
        assertThat(v.timeline()).extracting("article").contains("Lei 1/2025, art. 16.º", "Lei 1/2025, art. 6.º(3)");
    }

    @Test
    void law1_2025_art5_1_2_theReportKeepsWitnessesAndTheStateOfTheWorks_staffOnly() throws Exception {
        UUID id = open(null).id();
        var found = java.time.Instant.parse("2026-11-02T23:30:00Z");
        assertThatThrownBy(() -> enforcement.recordReport(id, found, "Maria S.", "Second floor roofed", ANA)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> enforcement.recordReport(id, found, null, " ", TINA)).hasMessage("err.enf.worksState");
        assertThatThrownBy(() -> enforcement.recordReport(id, java.time.Instant.parse("2027-01-01T00:00:00Z"), null, "x", TINA))
                .hasMessage("err.visit.time"); // not in the future
        var v = enforcement.recordReport(id, found, "Maria Soares, Pedro Lay", "Second floor roofed, workers present", TINA);
        assertThat(v.witnesses()).isEqualTo("Maria Soares, Pedro Lay");
        assertThat(v.worksState()).isEqualTo("Second floor roofed, workers present");
        assertThat(v.foundAt()).isEqualTo(found);
        assertThat(v.timeline()).extracting("article").contains("Lei 1/2025, art. 5.º(1)-(2)");
        // names never reach the public status or the history notes
        assertThat(mvc.perform(get("/api/public/stop-orders/" + v.reference())).andReturn().getResponse().getContentAsString())
                .doesNotContain("Maria").doesNotContain("Pedro").doesNotContain("roofed");
        assertThat(v.timeline()).noneMatch(e -> String.valueOf(e.note()).contains("Maria"));
    }

    @Test
    void law1_2025_art4_and_5_6_whoWasNotified_theOwnerToo_noNamesInTheHistory() {
        UUID id = open(null).id();
        LocalDate day = LocalDate.of(2026, 11, 3);
        assertThatThrownBy(() -> enforcement.notifyParty(id, EnforcementNotification.Party.OWNER, "Joao", day,
                EnforcementNotification.How.IN_PERSON, ANA)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> enforcement.notifyParty(id, EnforcementNotification.Party.FOREMAN, " ", day,
                EnforcementNotification.How.IN_PERSON, TINA)).hasMessage("err.enf.recipient");
        assertThatThrownBy(() -> enforcement.notifyParty(id, EnforcementNotification.Party.FOREMAN, "Paulo", LocalDate.of(2026, 11, 2),
                EnforcementNotification.How.IN_PERSON, TINA)).hasMessage("err.enf.noticeDate"); // before the order
        assertThatThrownBy(() -> enforcement.notifyParty(id, EnforcementNotification.Party.FOREMAN, "Paulo", day.plusDays(1),
                EnforcementNotification.How.IN_PERSON, TINA)).hasMessage("err.enf.noticeDate"); // in the future
        enforcement.notifyParty(id, EnforcementNotification.Party.FOREMAN, "Paulo Gusmao", day, EnforcementNotification.How.IN_PERSON, TINA);
        var v = enforcement.notifyParty(id, EnforcementNotification.Party.OWNER, "Joao Belo", day, EnforcementNotification.How.REGISTERED_MAIL, TINA);
        assertThat(v.notifications()).extracting("party").containsExactlyInAnyOrder(
                EnforcementNotification.Party.FOREMAN, EnforcementNotification.Party.OWNER);
        assertThat(v.notifications()).extracting("recipient").contains("Paulo Gusmao", "Joao Belo");
        assertThat(v.timeline()).extracting("article").contains("Lei 1/2025, art. 4.º", "Lei 1/2025, art. 5.º(6)");
        assertThat(v.timeline()).noneMatch(e -> String.valueOf(e.note()).contains("Paulo") || String.valueOf(e.note()).contains("Joao"));
    }

    @Test
    void law1_2025_art15_aComplaintOrAppealIsRecorded_andOnlyTheHeadOfServiceDecidesIt_once() {
        UUID id = open(null).id();
        enforcement.confirm(id, HEAD);
        assertThatThrownBy(() -> enforcement.fileAppeal(id, EnforcementAppeal.Kind.COMPLAINT, "The measure", LocalDate.of(2026, 11, 4), null, ANA))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> enforcement.fileAppeal(id, EnforcementAppeal.Kind.COMPLAINT, " ", LocalDate.of(2026, 11, 4), null, TINA))
                .hasMessage("err.enf.against");
        var v = enforcement.fileAppeal(id, EnforcementAppeal.Kind.HIERARCHICAL_APPEAL, "The decision to correct the works",
                LocalDate.of(2026, 11, 3), "Owner says the floor predates the law", TINA);
        UUID appeal = v.appeals().get(0).id();
        assertThat(v.appeals().get(0).outcome()).isEqualTo(EnforcementAppeal.Outcome.PENDING);

        assertThatThrownBy(() -> enforcement.decideAppeal(appeal, EnforcementAppeal.Outcome.REJECTED, "No grounds", TINA))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> enforcement.decideAppeal(appeal, EnforcementAppeal.Outcome.PENDING, "x", HEAD)).hasMessage("err.enf.outcome");
        assertThatThrownBy(() -> enforcement.decideAppeal(appeal, EnforcementAppeal.Outcome.REJECTED, " ", HEAD)).hasMessage("err.reasonRequired");
        v = enforcement.decideAppeal(appeal, EnforcementAppeal.Outcome.PARTLY_ACCEPTED, "Deadline extended; correction stays", HEAD);
        assertThat(v.appeals().get(0).outcome()).isEqualTo(EnforcementAppeal.Outcome.PARTLY_ACCEPTED);
        assertThat(v.appeals().get(0).decidedOn()).isEqualTo(LocalDate.of(2026, 11, 3));
        assertThatThrownBy(() -> enforcement.decideAppeal(appeal, EnforcementAppeal.Outcome.REJECTED, "again", HEAD))
                .hasMessage("err.enf.appealDecided");
        assertThat(v.timeline()).extracting("eventKey").contains("enf.ev.appealFiled", "enf.ev.appealDecided");
        assertThat(v.timeline()).extracting("article").contains("Lei 1/2025, art. 15.º");
    }
}
