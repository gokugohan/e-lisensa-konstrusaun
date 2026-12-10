package tl.elisensa.rules;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import tl.elisensa.applications.ApplicationDtos.CompletenessDecision;
import tl.elisensa.applications.ApplicationDtos.CreateApplication;
import tl.elisensa.applications.ApplicationDtos.ExtensionDecision;
import tl.elisensa.applications.ApplicationDtos.LicenceDecision;
import tl.elisensa.applications.ApplicationDtos.PreliminaryDecision;
import tl.elisensa.applications.ApplicationService;
import tl.elisensa.applications.LicenceStageService;
import tl.elisensa.applications.WorksService;
import tl.elisensa.clock.ClockKind;
import tl.elisensa.consultation.ConsultationBody;
import tl.elisensa.consultation.ConsultationService;
import tl.elisensa.consultation.Opinion;
import tl.elisensa.fees.FeeService;
import tl.elisensa.licence.LicenceDocumentService;
import tl.elisensa.rules.RuleSet.ClockStart;
import tl.elisensa.rules.RuleSet.Decider;
import tl.elisensa.rules.RuleSet.HolderOnNotice;
import tl.elisensa.rules.RuleSet.OpinionsRule;
import tl.elisensa.security.Caller;
import tl.elisensa.support.MovableClock;
import tl.elisensa.support.TestFiles;

/**
 * Legal settings (ADR 0016; questions 2, 4, 5, 7, 10, 11, 12 for MOP): only the legal administrator changes them,
 * always with a reason, as a new version; a submitted case keeps the version in force at submission. Docker required.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestFiles.class, RulesIT.Clocks.class, tl.elisensa.support.Postgres.class})
class RulesIT {


    @TestConfiguration
    static class Clocks {
        @Bean @Primary MovableClock testClock() { return new MovableClock(); }
    }

    static final Caller ANA = Caller.applicant("sub-ana");
    static final Caller TINA = Caller.technician("sub-tina");
    static final Caller DG = Caller.director("sub-dg");
    static final Caller LENA = Caller.legalAdmin("sub-lena");
    static final Caller FIRE_OFFICER = Caller.body("sub-fire", "FIRE");

    /** Version 1, as V12 installs it: the behaviour before legal settings existed. */
    static final RuleSet DEFAULTS = new RuleSet(List.of("ANLA", "FIRE", "EDTL", "BTL", "CIVIL_PROTECTION"),
            OpinionsRule.NONE_BLOCK, List.of(), Decider.TECHNICIAN, 6, ClockStart.TECHNICAL_DESIGNS, HolderOnNotice.INITIALS,
            12, 120, Decider.TECHNICIAN, "", false, RuleSet.OpinionSilence.FLAG, RuleSet.LateDesigns.FLAG, 10,
            Decider.TECHNICIAN, RuleSet.EnforcementDecider.DIRECTOR, true);

    @Autowired RulesService rules;
    @Autowired ApplicationService applications;
    @Autowired LicenceStageService stage;
    @Autowired ConsultationService consultations;
    @Autowired WorksService works;
    @Autowired FeeService fees;
    @Autowired LicenceDocumentService licences;
    @Autowired TestFiles.Docs docs;
    @Autowired MovableClock clock;
    @Autowired MockMvc mvc;

    /** Each test starts from the defaults (the settings live in the database shared by this class's tests). */
    @BeforeEach
    void reset() {
        clock.setDate("2026-11-03");
        set(DEFAULTS);
    }

    private void set(RuleSet r) {
        if (!rules.current().equals(r)) rules.change(r, "test", LENA);
    }

    private static RuleSet with(java.util.function.UnaryOperator<RuleSetBuilder> f) {
        return f.apply(new RuleSetBuilder(DEFAULTS)).build();
    }

    private UUID submitted() {
        UUID id = applications.createDraft(new CreateApplication("Ana Maria Ximenes", "BI-0061 4420", "DIL-CRR-04117",
                "extension", "residential", 2, new BigDecimal("150"), new BigDecimal("40000"), null,
                true, false, false, false), ANA).id();
        docs.complete(id, ANA, 1);
        applications.submit(id, null, ANA);
        return id;
    }

    private UUID inConsultation() {
        UUID id = submitted();
        applications.decideCompleteness(id, new CompletenessDecision("COMPLETE", "OK"), TINA);
        return id;
    }

    private UUID prelimApproved() {
        UUID id = inConsultation();
        applications.decidePreliminary(id, new PreliminaryDecision("APPROVE", "OK"), TINA);
        return id;
    }

    private UUID issued() {
        UUID id = prelimApproved();
        docs.complete(id, ANA, 2);
        stage.submitTechnicalDesigns(id, ANA);
        stage.proposeLicence(id, new LicenceDecision("APPROVE", "OK"), TINA);
        stage.decideLicence(id, new LicenceDecision("APPROVE", "OK"), DG);
        docs.complete(id, ANA, 3);
        fees.declarePaid(id, ANA);
        fees.decidePayment(id, true, null, TINA);
        stage.issueLicence(id, TINA);
        return id;
    }

    private static RequestPostProcessor login(String subject, String role) {
        return oidcLogin().idToken(t -> t.subject(subject)).authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    @Test
    void version1_isTheBehaviourBeforeSettings_andKnowsTheSameBodiesAsTheConsultationModule() {
        assertThat(rules.at(1)).isEqualTo(DEFAULTS);
        assertThat(RuleSet.KNOWN_BODIES)
                .isEqualTo(Arrays.stream(ConsultationBody.values()).map(Enum::name).collect(Collectors.toSet()));
    }

    @Test
    void onlyTheLegalAdministratorChangesSettings_withAReason_andEachChangeIsANewVersion() throws Exception {
        RuleSet next = with(b -> b.extensionMaxMonths(3));
        assertThatThrownBy(() -> rules.change(next, "MOP letter", TINA)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> rules.change(next, "MOP letter", DG)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> rules.change(next, " ", LENA)).hasMessage("err.reasonRequired");
        assertThatThrownBy(() -> rules.change(DEFAULTS, "same", LENA)).hasMessage("err.rules.unchanged");
        assertThatThrownBy(() -> rules.change(with(b -> b.defaultWorksMonths(24).maxWorksMonths(18)), "x", LENA))
                .hasMessage("err.rules.worksMonths");
        assertThatThrownBy(() -> rules.change(with(b -> b.consultedBodies(List.of("ANLA", "MUNICIPALITY"))), "x", LENA))
                .hasMessage("err.rules.unknownBody");
        assertThatThrownBy(() -> rules.change(with(b -> b.opinionsBeforeDecision(OpinionsRule.UNFAVOURABLE_BINDS)), "x", LENA))
                .hasMessage("err.rules.noBindingBodies");

        int before = rules.currentVersion();
        RulesService.Version v = rules.change(next, "MOP letter, question 5", LENA);
        assertThat(v.version()).isEqualTo(before + 1);
        assertThat(rules.history(LENA).getFirst().note()).isEqualTo("MOP letter, question 5");

        // over HTTP: everyone signed in reads the settings; only the legal administrator changes them
        mvc.perform(get("/api/rules").with(login("sub-ana", "applicant")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.settings.extensionMaxMonths").value(3));
        mvc.perform(get("/api/rules")).andExpect(status().isUnauthorized());
        String body = "{\"settings\":{\"consultedBodies\":[\"ANLA\"],\"opinionsBeforeDecision\":\"NONE_BLOCK\",\"bindingBodies\":[],"
                + "\"extensionGrantedBy\":\"TECHNICIAN\",\"extensionMaxMonths\":6,\"licenceClockFrom\":\"TECHNICAL_DESIGNS\","
                + "\"siteNoticeHolder\":\"INITIALS\",\"defaultWorksMonths\":12,\"maxWorksMonths\":120,\"lapseDeclaredBy\":\"TECHNICIAN\","
                + "\"inspectionCommittee\":\"\",\"simplifiedSkipsPrelim\":false,\"opinionSilence\":\"FLAG\",\"lateDesigns\":\"FLAG\","
                + "\"archiveNoticeDays\":10,\"worksExtensionGrantedBy\":\"TECHNICIAN\",\"enforcementDecidedBy\":\"DIRECTOR\",\"enforcementWorkingDays\":true},\"note\":\"test\"}";
        mvc.perform(post("/api/admin/rules").with(login("sub-tina", "mop-technician")).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/rules").with(login("sub-lena", "legal-admin")).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andExpect(jsonPath("$.byMe").value(true));
        mvc.perform(get("/api/applications").with(login("sub-lena", "legal-admin"))).andExpect(status().isForbidden());
    }

    @Test
    void q7_art22_6_aCaseKeepsTheSettingsInForceAtSubmission() {
        UUID before = prelimApproved();                       // submitted 3 Nov under "from the technical designs"
        set(with(b -> b.licenceClockFrom(ClockStart.APPLICATION)));
        UUID after = prelimApproved();                        // submitted 3 Nov under "from the application"
        assertThat(applications.find(before, ANA).rulesVersion()).isLessThan(applications.find(after, ANA).rulesVersion());

        clock.setDate("2026-11-20");
        for (UUID id : List.of(before, after)) {
            docs.complete(id, ANA, 2);
            stage.submitTechnicalDesigns(id, ANA);
        }
        var oldCase = applications.find(before, ANA).clock();
        var newCase = applications.find(after, ANA).clock();
        assertThat(oldCase.kind()).isEqualTo(ClockKind.LICENCE_DECISION);
        assertThat(oldCase.used()).isZero();                  // counts from the designs (20 Nov)
        assertThat(newCase.used()).isPositive();              // counts from the application (3 Nov)
    }

    @Test
    void q2_art15_3_onlyBodiesInTheSettingsCanBeConsulted() {
        set(with(b -> b.consultedBodies(List.of("ANLA", "FIRE", "EDTL", "CIVIL_PROTECTION"))));
        UUID id = inConsultation();
        assertThatThrownBy(() -> consultations.send(id, Set.of(ConsultationBody.BTL), TINA))
                .hasMessage("err.bodyNotConsulted");
        assertThat(consultations.send(id, Set.of(ConsultationBody.FIRE), TINA)).hasSize(1);
    }

    @Test
    void q4_arts13_4_and_15_opinionsCanBeRequired_orBindWhenUnfavourable() {
        set(with(b -> b.opinionsBeforeDecision(OpinionsRule.ALL_REQUIRED)));
        UUID waiting = inConsultation();
        consultations.send(waiting, Set.of(ConsultationBody.FIRE), TINA);
        assertThatThrownBy(() -> applications.decidePreliminary(waiting, new PreliminaryDecision("APPROVE", "OK"), TINA))
                .hasMessage("err.opinionsPending");

        set(with(b -> b.opinionsBeforeDecision(OpinionsRule.UNFAVOURABLE_BINDS).bindingBodies(List.of("FIRE"))));
        UUID bound = inConsultation();
        var sent = consultations.send(bound, Set.of(ConsultationBody.FIRE), TINA);
        consultations.answer(sent.getFirst().id(), Opinion.UNFAVOURABLE, "No fire exit", FIRE_OFFICER);
        assertThatThrownBy(() -> applications.decidePreliminary(bound, new PreliminaryDecision("APPROVE", "OK"), TINA))
                .hasMessage("err.bindingUnfavourable");
        applications.decidePreliminary(bound, new PreliminaryDecision("REFUSE", "Fire service: no fire exit"), TINA);
    }

    @Test
    void q5_art16_1_theDirectorGeneralCanBeTheOneWhoGrantsTheExtension_upToTheMaximum() {
        set(with(b -> b.extensionGrantedBy(Decider.DIRECTOR).extensionMaxMonths(3)));
        UUID id = prelimApproved();
        stage.requestExtension(id, "Structural engineer ill", ANA);
        assertThatThrownBy(() -> stage.decideExtension(id, new ExtensionDecision(true, 2, null), TINA))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> stage.decideExtension(id, new ExtensionDecision(true, 4, null), DG))
                .hasMessage("err.extensionLength");
        assertThat(stage.decideExtension(id, new ExtensionDecision(true, 3, null), DG).extension().granted()).isTrue();
    }

    @Test
    void q11_art25_theWorksPeriodCannotExceedTheMaximum_andTheDefaultApplies() {
        set(with(b -> b.defaultWorksMonths(9).maxWorksMonths(24)));
        assertThatThrownBy(() -> applications.createDraft(new CreateApplication("Ana Maria Ximenes", "BI-0061 4420",
                "DIL-CRR-04117", "extension", "residential", 2, new BigDecimal("150"), new BigDecimal("40000"), null,
                true, false, false, false, true, true, 36), ANA)).hasMessage("err.worksMonthsMax");
        assertThat(applications.find(submitted(), ANA).works().worksMonths()).isEqualTo(9); // none stated
    }

    @Test
    void q10_art27_and_q12_art30_siteNoticeHolderAndWhoDeclaresTheLapse() throws Exception {
        set(with(b -> b.siteNoticeHolder(HolderOnNotice.FULL_NAME).lapseDeclaredBy(Decider.DIRECTOR)));
        UUID id = issued();
        try (var pdf = Loader.loadPDF(licences.siteNotice(id, ANA).content())) {
            assertThat(new PDFTextStripper().getText(pdf)).contains("Ana Maria Ximenes");
        }
        clock.setDate(LocalDate.of(2027, 4, 30).toString()); // works not started within 90 working days
        assertThatThrownBy(() -> works.declareLapse(id, "Not started", TINA)).isInstanceOf(AccessDeniedException.class);
        assertThat(works.declareLapse(id, "Not started within 90 working days", DG).status().name()).isEqualTo("LAPSED");
    }

    // ---- Phase B: questions 1, 3, 6 and automatic lapse (12) ------------------------------------------

    @Autowired tl.elisensa.applications.DeadlineSweep sweep;
    @Autowired org.flowable.engine.ManagementService management;
    @Autowired tl.elisensa.applications.ApplicationRepository repo;

    private void fire(UUID id, String timer) {
        String pid = repo.findById(id).orElseThrow().getProcessInstanceId();
        var job = management.createTimerJobQuery().processInstanceId(pid).list().stream()
                .filter(j -> timer.equals(j.getElementId())).findFirst().orElseThrow();
        management.moveTimerToExecutableJob(job.getId()); // as if the deadline had passed; the engine runs it
    }

    private void await(java.util.function.BooleanSupplier done) throws InterruptedException {
        for (int i = 0; i < 75 && !done.getAsBoolean(); i++) Thread.sleep(200);
        assertThat(done.getAsBoolean()).isTrue();
    }

    @Test
    void q1_art11_aSimplifiedCaseCanGoStraightToTheLicenceDecision_withItsOpinionsThere() {
        set(with(b -> b.simplifiedSkipsPrelim(true).opinionsBeforeDecision(OpinionsRule.ALL_REQUIRED)));
        UUID id = applications.createDraft(new CreateApplication("Ana Maria Ximenes", "BI-0061 4420", "DIL-CRR-04117",
                "new", "residential", 1, new BigDecimal("80"), new BigDecimal("15000"), null,
                true, false, false, false), ANA).id();
        docs.complete(id, ANA, 1);
        applications.submit(id, null, ANA);
        var v = applications.decideCompleteness(id, new CompletenessDecision("COMPLETE", "OK"), TINA);
        assertThat(v.regime()).isEqualTo("SIMPLIFIED");
        assertThat(v.status().name()).isEqualTo("TECH_REVIEW");
        assertThat(v.directLicence()).isTrue();
        assertThat(v.clock().kind()).isEqualTo(ClockKind.LICENCE_DECISION);

        var sent = consultations.send(id, Set.of(ConsultationBody.FIRE), TINA); // opinions are asked in this stage
        assertThatThrownBy(() -> stage.proposeLicence(id, new LicenceDecision("APPROVE", "OK"), TINA))
                .hasMessage("err.opinionsPending");                          // Q4 applies to the proposal here
        consultations.answer(sent.getFirst().id(), Opinion.FAVOURABLE, null, FIRE_OFFICER);
        stage.proposeLicence(id, new LicenceDecision("APPROVE", "OK"), TINA);
        assertThat(stage.decideLicence(id, new LicenceDecision("APPROVE", "OK"), DG).status().name())
                .isEqualTo("LICENCE_APPROVED");

        // a full-regime case under the same settings still has the preliminary decision
        assertThat(applications.find(inConsultation(), ANA).status().name()).isEqualTo("CONSULTATIONS");
    }

    @Test
    void q3_art15_silenceCanCountAsAFavourableOpinion() {
        set(with(b -> b.opinionSilence(RuleSet.OpinionSilence.FAVOURABLE)));
        UUID id = inConsultation();
        consultations.send(id, Set.of(ConsultationBody.FIRE), TINA);
        sweep.run();
        assertThat(consultations.forApplication(id, TINA).getFirst().answeredOn()).isNull(); // not late yet

        clock.setDate("2027-01-15"); // more than 30 working days later
        sweep.run();
        var c = consultations.forApplication(id, TINA).getFirst();
        assertThat(c.result()).isEqualTo(Opinion.FAVOURABLE);
        assertThat(c.tacit()).isTrue();
        assertThat(applications.find(id, TINA).timeline()).filteredOn(e -> e.eventKey().equals("ev.tacitOpinion"))
                .extracting("actor", "note").containsExactly(org.assertj.core.groups.Tuple.tuple("system", "FIRE"));
    }

    @Test
    void q3_art15_orMopWaits_withItsClockAndDeadlineTimerPaused_untilTheOpinionArrives() {
        set(with(b -> b.opinionSilence(RuleSet.OpinionSilence.WAIT)));
        UUID id = inConsultation();
        var sent = consultations.send(id, Set.of(ConsultationBody.FIRE), TINA);
        clock.setDate("2027-01-15");
        sweep.run();
        String pid = repo.findById(id).orElseThrow().getProcessInstanceId();
        java.util.function.Supplier<java.util.Date> prelimDue = () -> management.createTimerJobQuery().processInstanceId(pid)
                .list().stream().filter(j -> "prelimDue".equals(j.getElementId())).findFirst().orElseThrow().getDuedate();
        java.util.Date year2099 = java.sql.Timestamp.valueOf("2099-01-01 00:00:00");
        assertThat(applications.find(id, TINA).clock().paused()).isTrue();
        assertThat(prelimDue.get()).isAfter(year2099);
        assertThatThrownBy(() -> applications.decidePreliminary(id, new PreliminaryDecision("APPROVE", "OK"), TINA))
                .hasMessage("err.opinionsPending");

        consultations.answer(sent.getFirst().id(), Opinion.FAVOURABLE, null, FIRE_OFFICER);
        assertThat(applications.find(id, TINA).clock().paused()).isFalse();
        assertThat(prelimDue.get()).isBefore(year2099);
        assertThat(applications.find(id, TINA).timeline()).extracting("eventKey")
                .contains("ev.clockPausedForOpinions", "ev.clockResumed");
        applications.decidePreliminary(id, new PreliminaryDecision("APPROVE", "OK"), TINA);
    }

    @Test
    void q6_art16_1_lateDesignsCanMakeTheApplicationLapse() throws Exception {
        set(with(b -> b.lateDesigns(RuleSet.LateDesigns.LAPSE)));
        UUID id = prelimApproved();
        fire(id, "techDesignsDue");
        await(() -> applications.find(id, ANA).status().name().equals("LAPSED"));
        assertThat(applications.find(id, ANA).timeline()).extracting("eventKey").contains("ev.designsLapsed");
    }

    @Test
    void q6_art16_1_orGetALastNotice_thenTheApplicationIsArchived() throws Exception {
        set(with(b -> b.lateDesigns(RuleSet.LateDesigns.ARCHIVE).archiveNoticeDays(5)));
        UUID sends = prelimApproved();
        UUID silent = prelimApproved();
        clock.setDate("2027-06-01"); // after the 6 months; the notice then ends in the future
        fire(sends, "techDesignsDue");
        fire(silent, "techDesignsDue");
        await(() -> applications.find(sends, ANA).clock().kind() == ClockKind.DESIGNS_LAST_NOTICE);
        assertThat(applications.find(sends, ANA).clock().limit()).isEqualTo(5);

        docs.complete(sends, ANA, 2); // sent within the notice: the case goes on
        assertThat(stage.submitTechnicalDesigns(sends, ANA).status().name()).isEqualTo("TECH_REVIEW");

        await(() -> applications.find(silent, ANA).clock().kind() == ClockKind.DESIGNS_LAST_NOTICE);
        fire(silent, "lastNoticeDue");
        await(() -> applications.find(silent, ANA).status().name().equals("ARCHIVED"));
    }

    @Test
    void q6_art16_1_byDefaultLateDesignsAreOnlyFlagged_andCanStillBeSent() throws Exception {
        UUID id = prelimApproved();
        fire(id, "techDesignsDue");
        await(() -> applications.find(id, ANA).timeline().stream().anyMatch(e -> e.eventKey().equals("ev.overdue")));
        docs.complete(id, ANA, 2);
        assertThat(stage.submitTechnicalDesigns(id, ANA).status().name()).isEqualTo("TECH_REVIEW");
    }

    @Test
    void q12_art30_theLapseCanBeAutomatic_andThenNoPersonDeclaresIt() {
        set(with(b -> b.lapseDeclaredBy(Decider.AUTOMATIC)));
        UUID id = issued();
        clock.setDate("2027-04-30"); // works not started within 90 working days
        assertThatThrownBy(() -> works.declareLapse(id, "Not started", TINA)).isInstanceOf(AccessDeniedException.class);
        sweep.run();
        var v = applications.find(id, ANA);
        assertThat(v.status().name()).isEqualTo("LAPSED");
        assertThat(v.timeline()).filteredOn(e -> e.eventKey().equals("ev.lapseDeclared"))
                .extracting("actor", "note").containsExactly(org.assertj.core.groups.Tuple.tuple("system", "START_WORKS"));
    }

    @Test
    void phaseB_settingsAreValidated() {
        assertThatThrownBy(() -> rules.change(with(b -> b.extensionGrantedBy(Decider.AUTOMATIC)), "x", LENA))
                .hasMessage("err.rules.extensionAutomatic");
        assertThatThrownBy(() -> rules.change(with(b -> b.archiveNoticeDays(0)), "x", LENA))
                .hasMessage("err.rules.archiveNotice");
    }

    /** Test helper: copy of a RuleSet with some fields changed. */
    static final class RuleSetBuilder {
        List<String> consultedBodies; OpinionsRule opinionsBeforeDecision; List<String> bindingBodies; Decider extensionGrantedBy;
        int extensionMaxMonths; ClockStart licenceClockFrom; HolderOnNotice siteNoticeHolder; int defaultWorksMonths;
        int maxWorksMonths; Decider lapseDeclaredBy; String inspectionCommittee; boolean simplifiedSkipsPrelim;
        RuleSet.OpinionSilence opinionSilence; RuleSet.LateDesigns lateDesigns; int archiveNoticeDays;
        Decider worksExtensionGrantedBy; RuleSet.EnforcementDecider enforcementDecidedBy; boolean enforcementWorkingDays;

        RuleSetBuilder(RuleSet r) {
            consultedBodies = r.consultedBodies(); opinionsBeforeDecision = r.opinionsBeforeDecision();
            bindingBodies = r.bindingBodies(); extensionGrantedBy = r.extensionGrantedBy(); extensionMaxMonths = r.extensionMaxMonths();
            licenceClockFrom = r.licenceClockFrom(); siteNoticeHolder = r.siteNoticeHolder(); defaultWorksMonths = r.defaultWorksMonths();
            maxWorksMonths = r.maxWorksMonths(); lapseDeclaredBy = r.lapseDeclaredBy(); inspectionCommittee = r.inspectionCommittee();
            simplifiedSkipsPrelim = r.simplifiedSkipsPrelim(); opinionSilence = r.opinionSilence(); lateDesigns = r.lateDesigns();
            archiveNoticeDays = r.archiveNoticeDays(); worksExtensionGrantedBy = r.worksExtensionGrantedBy();
            enforcementDecidedBy = r.enforcementDecidedBy(); enforcementWorkingDays = r.enforcementWorkingDays();
        }

        RuleSet build() {
            return new RuleSet(consultedBodies, opinionsBeforeDecision, bindingBodies, extensionGrantedBy, extensionMaxMonths,
                    licenceClockFrom, siteNoticeHolder, defaultWorksMonths, maxWorksMonths, lapseDeclaredBy, inspectionCommittee,
                    simplifiedSkipsPrelim, opinionSilence, lateDesigns, archiveNoticeDays, worksExtensionGrantedBy,
                    enforcementDecidedBy, enforcementWorkingDays);
        }

        RuleSetBuilder consultedBodies(List<String> v) { consultedBodies = v; return this; }
        RuleSetBuilder opinionsBeforeDecision(OpinionsRule v) { opinionsBeforeDecision = v; return this; }
        RuleSetBuilder bindingBodies(List<String> v) { bindingBodies = v; return this; }
        RuleSetBuilder extensionGrantedBy(Decider v) { extensionGrantedBy = v; return this; }
        RuleSetBuilder extensionMaxMonths(int v) { extensionMaxMonths = v; return this; }
        RuleSetBuilder licenceClockFrom(ClockStart v) { licenceClockFrom = v; return this; }
        RuleSetBuilder siteNoticeHolder(HolderOnNotice v) { siteNoticeHolder = v; return this; }
        RuleSetBuilder defaultWorksMonths(int v) { defaultWorksMonths = v; return this; }
        RuleSetBuilder maxWorksMonths(int v) { maxWorksMonths = v; return this; }
        RuleSetBuilder lapseDeclaredBy(Decider v) { lapseDeclaredBy = v; return this; }
        RuleSetBuilder simplifiedSkipsPrelim(boolean v) { simplifiedSkipsPrelim = v; return this; }
        RuleSetBuilder opinionSilence(RuleSet.OpinionSilence v) { opinionSilence = v; return this; }
        RuleSetBuilder lateDesigns(RuleSet.LateDesigns v) { lateDesigns = v; return this; }
        RuleSetBuilder archiveNoticeDays(int v) { archiveNoticeDays = v; return this; }
        RuleSetBuilder worksExtensionGrantedBy(Decider v) { worksExtensionGrantedBy = v; return this; }
        RuleSetBuilder enforcementDecidedBy(RuleSet.EnforcementDecider v) { enforcementDecidedBy = v; return this; }
    }
}
