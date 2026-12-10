package tl.elisensa.applications;

import org.springframework.context.annotation.Import;
import tl.elisensa.support.TestFiles;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import tl.elisensa.applications.ApplicationDtos.ApplicationView;
import tl.elisensa.applications.ApplicationDtos.CompletenessDecision;
import tl.elisensa.applications.ApplicationDtos.CreateApplication;
import tl.elisensa.clock.ClockKind;
import tl.elisensa.eligibility.EligibilityRequest;
import tl.elisensa.eligibility.EligibilityService;
import tl.elisensa.security.Caller;
import tl.elisensa.support.MovableClock;

/** End-to-end Sprint 0 slice against a real PostgreSQL (Docker required). */
@SpringBootTest
@Import({TestFiles.class, tl.elisensa.support.Postgres.class})
class LicensingFlowIT {


    @TestConfiguration
    static class Clocks {
        @Bean @Primary MovableClock testClock() { return new MovableClock(); }
    }

    static final Caller ANA = Caller.applicant("sub-ana");
    static final Caller TINA = Caller.technician("sub-tina");

    @Autowired ApplicationService service;
    @Autowired TestFiles.Docs docs;
    @Autowired EligibilityService eligibility;
    @Autowired MovableClock clock;

    private static CreateApplication house(int floors, String area, String cost) {
        return new CreateApplication("Ana Maria Ximenes", "BI-0061 4420", "DIL-CRR-04117", "extension",
                "residential", floors, new BigDecimal(area), new BigDecimal(cost), "Andar daruak",
                true, false, false, false);
    }

    @Test
    void eligibilityTable_followsArticles4_6_7_11() {
        assertThat(eligibility.check(req("maintenance", true, false, 3, 500, 200_000)).outcome()).isEqualTo("EXEMPT");
        assertThat(eligibility.check(req("new", true, false, 1, 80, 20_000)).outcome()).isEqualTo("NOT_ALLOWED");
        assertThat(eligibility.check(req("new", false, true, 2, 300, 90_000)).outcome()).isEqualTo("PUBLIC_OPINION");
        assertThat(eligibility.check(req("new", false, false, 1, 80, 20_000)).outcome()).isEqualTo("SIMPLIFIED");
        assertThat(eligibility.check(req("new", false, false, 2, 80, 20_000)).outcome()).isEqualTo("FULL");
    }

    @Test
    void art13_completenessCheck_withCorrectionLoop() {
        CreateApplication facts = house(2, "150", "40000");
        ApplicationView draft = service.createDraft(facts, ANA);
        assertThat(draft.status()).isEqualTo(ApplicationStatus.DRAFT);
        assertThat(draft.reference()).startsWith("LC-2026-");

        docs.complete(draft.id(), ANA, 1); // art. 10(2): the required documents first
        ApplicationView submitted = service.submit(draft.id(), facts, ANA);
        assertThat(submitted.status()).isEqualTo(ApplicationStatus.SUBMITTED);
        assertThat(submitted.regime()).isEqualTo("FULL");
        assertThat(submitted.clock().kind()).isEqualTo(ClockKind.COMPLETENESS_CHECK);
        assertThat(submitted.clock().left()).isEqualTo(30);

        // Art. 54: working days. 3-6, 9-11, 13, 16, 17 Nov = 10 (12 Nov is a holiday), so Tue 17 Nov.
        clock.advance(Duration.ofDays(15));
        ApplicationView waiting = service.decideCompleteness(draft.id(),
                new CompletenessDecision("CORRECTIONS", "Planta kadastrál la le'e"), TINA);
        assertThat(waiting.status()).isEqualTo(ApplicationStatus.WAITING_APPLICANT);
        assertThat(waiting.clock().paused()).isTrue();
        assertThat(waiting.clock().used()).isEqualTo(10);

        clock.advance(Duration.ofDays(7)); // applicant takes a week: MOP clock must not move
        ApplicationView back = service.submitCorrections(draft.id(), ANA);
        assertThat(back.status()).isEqualTo(ApplicationStatus.SUBMITTED);
        assertThat(back.clock().paused()).isFalse();
        assertThat(back.clock().used()).isEqualTo(10);

        ApplicationView complete = service.decideCompleteness(draft.id(), new CompletenessDecision("COMPLETE", "OK"), TINA);
        assertThat(complete.status()).isEqualTo(ApplicationStatus.CONSULTATIONS);
        assertThat(complete.clock().kind()).isEqualTo(ClockKind.PRELIMINARY_DECISION);
        assertThat(complete.timeline()).extracting("eventKey")
                .filteredOn(k -> !k.equals("ev.documentUploaded"))
                .containsExactly("ev.created", "ev.submitted", "ev.itemsRequested", "ev.answered", "ev.complete");
    }

    @Test
    void exemptWorksCannotBeSubmittedAsLicence() {
        CreateApplication risky = new CreateApplication("Mário Pinto", "BI-0029 5521", "DIL-DAL-02305", "new",
                "residential", 1, new BigDecimal("80"), new BigDecimal("20000"), null, true, true, false, false);
        ApplicationView draft = service.createDraft(risky, ANA);
        assertThatThrownBy(() -> service.submit(draft.id(), risky, ANA))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("err.notLicensable.NOT_ALLOWED");
    }

    private static EligibilityRequest req(String work, boolean risk, boolean pub, int floors, double area, double cost) {
        return new EligibilityRequest(work, risk, pub, true, false, cost, false, floors, false, area);
    }

}
