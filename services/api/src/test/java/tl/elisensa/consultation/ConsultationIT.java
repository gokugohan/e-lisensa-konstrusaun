package tl.elisensa.consultation;

import org.springframework.context.annotation.Import;
import tl.elisensa.support.TestFiles;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Duration;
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
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import tl.elisensa.applications.ApplicationDtos.ApplicationView;
import tl.elisensa.applications.ApplicationDtos.CompletenessDecision;
import tl.elisensa.applications.ApplicationDtos.CreateApplication;
import tl.elisensa.applications.ApplicationDtos.PreliminaryDecision;
import tl.elisensa.applications.ApplicationService;
import tl.elisensa.applications.ApplicationStatus;
import tl.elisensa.audit.AuditService;
import tl.elisensa.clock.ClockKind;
import tl.elisensa.consultation.ConsultationDtos.BodyConsultationView;
import tl.elisensa.consultation.ConsultationDtos.ConsultationView;
import tl.elisensa.security.Caller;
import tl.elisensa.support.MovableClock;

/**
 * Sprint 2: external consultations (DL 9/2022 art. 15) and the preliminary design decision (art. 13(4)),
 * against a real PostgreSQL (Docker required).
 */
@SpringBootTest
@Import({TestFiles.class, tl.elisensa.support.Postgres.class})
@AutoConfigureMockMvc
class ConsultationIT {


    @TestConfiguration
    static class Clocks {
        @Bean @Primary MovableClock testClock() { return new MovableClock(); }
    }

    static final Caller ANA = Caller.applicant("sub-ana");
    static final Caller TINA = Caller.technician("sub-tina");
    static final Caller ANLA = Caller.body("sub-anla", "ANLA");
    static final Caller FIRE = Caller.body("sub-fire", "FIRE");

    @Autowired ApplicationService applications;
    @Autowired TestFiles.Docs docs;
    @Autowired ConsultationService consultations;
    @Autowired AuditService audit;
    @Autowired MovableClock clock;
    @Autowired MockMvc mvc;

    @BeforeEach
    void startOfWeek() {
        clock.setDate("2026-11-03"); // Tue 3 Nov 2026
    }

    /** An application whose completeness check is done: status CONSULTATIONS, 90-day clock running. */
    private UUID applicationInConsultations() {
        CreateApplication facts = new CreateApplication("Ana Maria Ximenes", "BI-0061 4420", "DIL-CRR-04117",
                "extension", "residential", 2, new BigDecimal("150"), new BigDecimal("40000"), "Andar daruak",
                true, false, false, false);
        UUID id = applications.createDraft(facts, ANA).id();
        docs.complete(id, ANA, 1);
        applications.submit(id, facts, ANA);
        ApplicationView v = applications.decideCompleteness(id, new CompletenessDecision("COMPLETE", "OK"), TINA);
        assertThat(v.status()).isEqualTo(ApplicationStatus.CONSULTATIONS);
        return id;
    }

    @Test
    void art15_3_eachBodyHasItsOwn30WorkingDayClock_besideTheCaseClock() {
        UUID id = applicationInConsultations();
        var sent = consultations.send(id, Set.of(ConsultationBody.ANLA, ConsultationBody.FIRE), TINA);

        assertThat(sent).hasSize(2);
        for (ConsultationView c : sent) {
            assertThat(c.clock().kind()).isEqualTo(ClockKind.EXTERNAL_OPINION);
            assertThat(c.clock().limit()).isEqualTo(30);
            assertThat(c.clock().owner()).isEqualTo(ClockKind.Owner.EXTERNAL_BODY);
        }
        // The case clock (art. 13(4), 90 days) is untouched by the consultation clocks.
        assertThat(applications.find(id, TINA).clock().kind()).isEqualTo(ClockKind.PRELIMINARY_DECISION);
        // Asking the same body twice does not start a second clock.
        assertThat(consultations.send(id, Set.of(ConsultationBody.ANLA), TINA)).hasSize(2);
    }

    @Test
    void art54_opinionClockCountsWorkingDays_crossingHolidays() {
        UUID id = applicationInConsultations();
        consultations.send(id, Set.of(ConsultationBody.EDTL), TINA); // sent Tue 3 Nov

        // 12 Nov (Youth Day), 7 and 8 Dec are holidays. 30th working day after 3 Nov = Fri 18 Dec.
        clock.setDate("2026-12-18");
        var onTheLastDay = consultations.forApplication(id, TINA).getFirst().clock();
        assertThat(onTheLastDay.used()).isEqualTo(30);
        assertThat(onTheLastDay.left()).isZero();
        assertThat(onTheLastDay.overdue()).isFalse();

        clock.setDate("2026-12-21"); // next working day: silence is flagged, nothing more is assumed
        var late = consultations.forApplication(id, TINA).getFirst().clock();
        assertThat(late.overdue()).isTrue();
        assertThat(applications.find(id, TINA).status()).isEqualTo(ApplicationStatus.CONSULTATIONS);
    }

    @Test
    void art15_aBodyAnswersOnlyItsOwnConsultation_andNeedsReasonsToObject() {
        UUID id = applicationInConsultations();
        consultations.send(id, Set.of(ConsultationBody.ANLA, ConsultationBody.FIRE), TINA);
        String ref = applications.find(id, TINA).reference();
        BodyConsultationView anlaItem = consultations.forBody(ANLA).stream()
                .filter(c -> c.reference().equals(ref)).findFirst().orElseThrow();

        // The fire service cannot see or answer ANLA's request: it looks like it does not exist.
        assertThatThrownBy(() -> consultations.getForBody(anlaItem.id(), FIRE)).isInstanceOf(NoSuchElementException.class);
        assertThatThrownBy(() -> consultations.answer(anlaItem.id(), Opinion.FAVOURABLE, null, FIRE))
                .isInstanceOf(NoSuchElementException.class);

        // Reasons are required for anything but a favourable opinion (R17).
        assertThatThrownBy(() -> consultations.answer(anlaItem.id(), Opinion.UNFAVOURABLE, "  ", ANLA))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("err.reasonRequired");

        BodyConsultationView done = consultations.answer(anlaItem.id(), Opinion.CONDITIONAL, "Drainage plan needed", ANLA);
        assertThat(done.result()).isEqualTo(Opinion.CONDITIONAL);
        assertThat(done.clock()).isNull(); // answered: its clock has stopped
        assertThatThrownBy(() -> consultations.answer(anlaItem.id(), Opinion.FAVOURABLE, null, ANLA))
                .isInstanceOf(IllegalStateException.class).hasMessage("err.consultationAnswered");

        // The other body's clock keeps running; the case clock is untouched.
        var views = consultations.forApplication(id, TINA);
        assertThat(views.stream().filter(v -> v.body() == ConsultationBody.FIRE).findFirst().orElseThrow().clock()).isNotNull();
        assertThat(applications.find(id, TINA).clock().kind()).isEqualTo(ClockKind.PRELIMINARY_DECISION);

        // Transparency: the applicant sees the opinions on their own case, with the reasons; no one else does.
        var seen = consultations.forApplicant(id, Caller.applicant(applications.byId(id).getOwnerSubject()));
        assertThat(seen).extracting("body", "result").contains(org.assertj.core.groups.Tuple.tuple(ConsultationBody.ANLA, Opinion.CONDITIONAL));
        assertThat(seen).extracting("note").contains("Drainage plan needed");
        assertThatThrownBy(() -> consultations.forApplicant(id, Caller.applicant("sub-someone-else")))
                .isInstanceOf(NoSuchElementException.class);

        // Audit (art. 15(3)): who asked, who answered.
        var events = audit.timeline(id).stream().filter(e -> e.getEventKey().startsWith("ev.consultation")).toList();
        assertThat(events).extracting("eventKey").containsExactly("ev.consultationsSent", "ev.consultationAnswered");
        assertThat(events).extracting("actor").containsExactly("officer", "body");
        assertThat(events).extracting("article").containsOnly("DL 9/2022, art. 15.º(3)");
    }

    @Test
    void art13_4_approvalStartsTechnicalDesignsClock_andEndsOpenOpinions() {
        UUID id = applicationInConsultations();
        consultations.send(id, Set.of(ConsultationBody.BTL), TINA);

        ApplicationView v = applications.decidePreliminary(id, new PreliminaryDecision("APPROVE", "Anteprojetu OK"), TINA);

        assertThat(v.status()).isEqualTo(ApplicationStatus.PRELIM_APPROVED);
        assertThat(v.clock().kind()).isEqualTo(ClockKind.TECHNICAL_DESIGNS); // art. 16(1): 6 months
        assertThat(v.clock().limit()).isEqualTo(6);
        assertThat(v.clock().unit()).isEqualTo(ClockKind.Unit.MONTHS);
        assertThat(consultations.forApplication(id, TINA).getFirst().clock()).isNull(); // opinion clock ended
        assertThat(v.timeline()).extracting("eventKey").contains("ev.consultationsSent", "ev.prelimApproved");
        // Late answers are no longer accepted once the case has moved on.
        UUID consultationId = consultations.forApplication(id, TINA).getFirst().id();
        assertThatThrownBy(() -> consultations.answer(consultationId, Opinion.FAVOURABLE, null, Caller.body("s", "BTL")))
                .isInstanceOf(IllegalStateException.class).hasMessage("err.consultationClosed");
    }

    @Test
    void art13_4_refusalNeedsWrittenReasons() {
        UUID id = applicationInConsultations();
        assertThatThrownBy(() -> applications.decidePreliminary(id, new PreliminaryDecision("REFUSE", " "), TINA))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("err.reasonRequired");

        ApplicationView v = applications.decidePreliminary(id, new PreliminaryDecision("REFUSE", "Risk area, art. 4(3)"), TINA);
        assertThat(v.status()).isEqualTo(ApplicationStatus.REFUSED);
        assertThat(v.timeline()).extracting("eventKey").contains("ev.prelimRefused");
    }

    @Test
    void consultationsOnlyOpenAfterTheCompletenessCheck() {
        CreateApplication facts = new CreateApplication("Ana Maria Ximenes", "BI-0061 4420", "DIL-CRR-04117",
                "extension", "residential", 2, new BigDecimal("150"), new BigDecimal("40000"), null,
                true, false, false, false);
        UUID id = applications.createDraft(facts, ANA).id();
        docs.complete(id, ANA, 1);
        applications.submit(id, facts, ANA); // still SUBMITTED: completeness not yet decided
        assertThatThrownBy(() -> consultations.send(id, Set.of(ConsultationBody.FIRE), TINA))
                .isInstanceOf(IllegalStateException.class).hasMessage("err.notInConsultations");
    }

    // ---- HTTP: roles and data minimisation ---------------------------------------------------

    private static RequestPostProcessor login(String subject, String... roles) {
        java.util.List<org.springframework.security.core.GrantedAuthority> authorities = java.util.Arrays.stream(roles)
                .<org.springframework.security.core.GrantedAuthority>map(r -> new SimpleGrantedAuthority("ROLE_" + r)).toList();
        return oidcLogin().idToken(t -> t.subject(subject)).authorities(authorities);
    }

    @Test
    void bodiesSeeTheWorksButNeverTheApplicantsIdentity_andStayOutOfEverythingElse() throws Exception {
        UUID id = applicationInConsultations();
        consultations.send(id, Set.of(ConsultationBody.ANLA), TINA);
        var anla = login("sub-anla", "body-anla");

        String json = mvc.perform(get("/api/body/consultations").with(anla)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(json).contains("DIL-CRR-04117").contains("residential")
                .doesNotContain("Ana Maria Ximenes").doesNotContain("BI-0061 4420").doesNotContain("applicant");

        mvc.perform(get("/api/officer/queue").with(anla)).andExpect(status().isForbidden());
        mvc.perform(get("/api/applications/" + id).with(anla)).andExpect(status().isForbidden());
        mvc.perform(get("/api/me").with(anla)).andExpect(status().isOk());
        // Applicants and staff are not bodies.
        mvc.perform(get("/api/body/consultations").with(login("sub-ana", "applicant"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/body/consultations").with(login("sub-tina", "mop-technician"))).andExpect(status().isForbidden());
    }

    @Test
    void onlyTechniciansSendConsultations_andBodiesAnswerOverHttp() throws Exception {
        UUID id = applicationInConsultations();
        String send = "{\"bodies\":[\"FIRE\"]}";
        mvc.perform(post("/api/officer/applications/" + id + "/consultations").with(login("sub-ana", "applicant")).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(send)).andExpect(status().isForbidden());
        mvc.perform(post("/api/officer/applications/" + id + "/consultations").with(login("sub-tina", "mop-technician")).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(send)).andExpect(status().isCreated());

        String ref = applications.find(id, TINA).reference();
        UUID cid = consultations.forBody(FIRE).stream().filter(c -> c.reference().equals(ref)).findFirst().orElseThrow().id();
        var fire = login("sub-fire", "body-fire");
        mvc.perform(post("/api/body/consultations/" + cid + "/opinion").with(fire)
                .contentType(MediaType.APPLICATION_JSON).content("{\"result\":\"FAVOURABLE\"}"))
                .andExpect(status().isForbidden()); // no CSRF token
        mvc.perform(post("/api/body/consultations/" + cid + "/opinion").with(fire).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"result\":\"FAVOURABLE\"}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/body/consultations/" + cid + "/opinion").with(login("sub-anla", "body-anla")).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"result\":\"FAVOURABLE\"}"))
                .andExpect(status().isNotFound());
    }
}
