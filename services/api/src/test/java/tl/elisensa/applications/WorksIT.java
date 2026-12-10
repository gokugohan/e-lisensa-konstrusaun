package tl.elisensa.applications;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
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
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import tl.elisensa.applications.ApplicationDtos.ApplicationView;
import tl.elisensa.applications.ApplicationDtos.CompletenessDecision;
import tl.elisensa.applications.ApplicationDtos.CreateApplication;
import tl.elisensa.applications.ApplicationDtos.InspectionResult;
import tl.elisensa.applications.ApplicationDtos.InspectionSchedule;
import tl.elisensa.applications.ApplicationDtos.LicenceDecision;
import tl.elisensa.applications.ApplicationDtos.PreliminaryDecision;
import tl.elisensa.calendar.CalendarService;
import tl.elisensa.clock.ClockKind;
import tl.elisensa.fees.FeeService;
import tl.elisensa.licence.LicenceDocumentService;
import tl.elisensa.security.Caller;
import tl.elisensa.shared.MissingDocumentsException;
import tl.elisensa.support.MovableClock;
import tl.elisensa.support.TestFiles;

/**
 * Sprint 6: works (arts. 25, 28, 30), final inspection (arts. 38-39), use licence (art. 43), lapse declared by MOP
 * (art. 30, owner's choice: flagged, then declared by a technician with reasons). Docker required.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestFiles.class, WorksIT.Clocks.class, tl.elisensa.support.Postgres.class})
class WorksIT {


    @TestConfiguration
    static class Clocks {
        @Bean @Primary MovableClock testClock() { return new MovableClock(); }
    }

    static final Caller ANA = Caller.applicant("sub-ana");
    static final Caller BRUNO = Caller.applicant("sub-bruno");
    static final Caller TINA = Caller.technician("sub-tina");
    static final Caller DG = Caller.director("sub-dg");

    @Autowired ApplicationService applications;
    @Autowired LicenceStageService stage;
    @Autowired WorksService works;
    @Autowired FeeService fees;
    @Autowired LicenceDocumentService licences;
    @Autowired CalendarService calendar;
    @Autowired TestFiles.Docs docs;
    @Autowired MovableClock clock;
    @Autowired MockMvc mvc;

    /** All the way to an issued licence (arts. 10-26); the applicant states 12 months, the proposal may change it. */
    private UUID issued(Integer proposedMonths) {
        clock.setDate("2026-11-03");
        UUID id = applications.createDraft(new CreateApplication("Ana Maria Ximenes", "BI-0061 4420", "DIL-CRR-04117",
                "extension", "residential", 2, new BigDecimal("150"), new BigDecimal("40000"), null,
                true, false, false, false, true, true, 12), ANA).id();
        docs.complete(id, ANA, 1);
        applications.submit(id, null, ANA);
        applications.decideCompleteness(id, new CompletenessDecision("COMPLETE", "OK"), TINA);
        applications.decidePreliminary(id, new PreliminaryDecision("APPROVE", "OK"), TINA);
        docs.complete(id, ANA, 2);
        stage.submitTechnicalDesigns(id, ANA);
        stage.proposeLicence(id, new LicenceDecision("APPROVE", "OK", proposedMonths), TINA);
        stage.decideLicence(id, new LicenceDecision("APPROVE", "OK"), DG);
        docs.complete(id, ANA, 3);
        fees.declarePaid(id, ANA);
        fees.decidePayment(id, true, null, TINA);
        stage.issueLicence(id, TINA);
        return id;
    }

    private static String text(byte[] pdf) throws Exception {
        try (var doc = Loader.loadPDF(pdf)) {
            return new PDFTextStripper().getText(doc);
        }
    }

    private static RequestPostProcessor anonymous() {
        return r -> r;
    }

    @Test
    void art25_to_43_worksStopResume_inspectionWithCorrections_thenUseLicence() throws Exception {
        UUID id = issued(18);
        ApplicationView v = applications.find(id, ANA);
        assertThat(v.works().worksMonths()).isEqualTo(18); // art. 25: the technician's proposal changed the 12 months
        assertThat(text(licences.licence(id, ANA).content())).contains("18 fulan", "18 meses");
        assertThatThrownBy(() -> works.start(id, BRUNO)).isInstanceOf(NoSuchElementException.class);

        // art. 30: works start; the works period of the licence runs
        v = works.start(id, ANA);
        assertThat(v.status()).isEqualTo(ApplicationStatus.WORKS);
        assertThat(v.works().startedOn()).isEqualTo(LocalDate.of(2026, 11, 3));
        assertThat(v.clock().kind()).isEqualTo(ClockKind.WORKS_PERIOD);
        assertThat(v.clock().limit()).isEqualTo(18);

        // art. 30: stopped works show the 30-working-day stoppage clock; no inspection while stopped
        v = works.stop(id, "Rainy season", ANA);
        assertThat(v.clock().kind()).isEqualTo(ClockKind.WORKS_STOPPAGE);
        assertThat(v.works().lapseGround()).isFalse();
        assertThatThrownBy(() -> works.requestInspection(id, ANA)).hasMessage("err.worksStopped");
        v = works.resume(id, ANA);
        assertThat(v.clock().kind()).isEqualTo(ClockKind.WORKS_PERIOD);

        // art. 38: the as-built drawings, site logbook and final declaration come first
        assertThatThrownBy(() -> works.requestInspection(id, ANA)).isInstanceOf(MissingDocumentsException.class);
        docs.complete(id, ANA, 4);
        v = works.requestInspection(id, ANA);
        assertThat(v.status()).isEqualTo(ApplicationStatus.INSPECTION_REQUESTED);
        assertThat(v.clock().kind()).isEqualTo(ClockKind.FINAL_INSPECTION);

        // art. 38: the committee is notified at least 15 working days ahead
        LocalDate earliest = calendar.addWorkingDays(LocalDate.of(2026, 11, 3), 15);
        assertThatThrownBy(() -> works.schedule(id, new InspectionSchedule(earliest.minusDays(1), "Eng. T. (MOP)"), TINA))
                .hasMessage("err.inspectionTooSoon");
        assertThatThrownBy(() -> works.schedule(id, new InspectionSchedule(earliest, "Eng. T. (MOP)"), ANA))
                .isInstanceOf(AccessDeniedException.class);
        v = works.schedule(id, new InspectionSchedule(earliest, "Eng. T. (MOP), Arq. R. (Municipality)"), TINA);
        assertThat(v.works().inspection().scheduledFor()).isEqualTo(earliest);
        assertThatThrownBy(() -> works.record(id, new InspectionResult("APPROVED", null), TINA))
                .hasMessage("err.inspectionNotYet");

        // art. 39: corrections need reasons and send the works back, within the same works period
        clock.setDate(earliest.toString());
        assertThatThrownBy(() -> works.record(id, new InspectionResult("CORRECTIONS", " "), TINA))
                .hasMessage("err.reasonRequired");
        v = works.record(id, new InspectionResult("CORRECTIONS", "Handrail missing on the stairs"), TINA);
        assertThat(v.status()).isEqualTo(ApplicationStatus.WORKS);
        assertThat(v.clock().kind()).isEqualTo(ClockKind.WORKS_PERIOD);
        assertThat(v.works().inspection().result()).isEqualTo("CORRECTIONS");

        // asked again the same day, inspected again, approved
        v = works.requestInspection(id, ANA);
        assertThat(v.works().inspection().result()).isNull();
        LocalDate second = calendar.addWorkingDays(earliest, 15);
        works.schedule(id, new InspectionSchedule(second, "Eng. T. (MOP)"), TINA);
        clock.setDate(second.toString());
        v = works.record(id, new InspectionResult("APPROVED", null), TINA);
        assertThat(v.status()).isEqualTo(ApplicationStatus.INSPECTION_APPROVED);
        assertThat(v.clock().kind()).isEqualTo(ClockKind.USE_LICENCE); // art. 43: 30 working days

        // art. 43: only MOP issues the use licence
        assertThatThrownBy(() -> works.issueUseLicence(id, ANA)).isInstanceOf(AccessDeniedException.class);
        v = works.issueUseLicence(id, TINA);
        assertThat(v.status()).isEqualTo(ApplicationStatus.COMPLETED);
        assertThat(v.useLicenceNumber()).matches("UL-\\d{4}-\\d{4}");
        assertThat(v.clock()).isNull();
        assertThat(v.timeline()).extracting("eventKey").contains("ev.worksMonthsChanged", "ev.worksStarted",
                "ev.worksStopped", "ev.worksResumed", "ev.inspectionRequested", "ev.inspectionScheduled",
                "ev.inspectionCorrections", "ev.inspectionApproved", "ev.useLicenceIssued");

        byte[] usePdf = licences.useLicence(id, ANA).content();
        java.nio.file.Files.write(java.nio.file.Path.of("target", "use-licence-sample.pdf"), usePdf); // for a visual check
        String t = text(usePdf);
        assertThat(t).contains("LISENSA UTILIZASAUN", "LICENÇA DE UTILIZAÇÃO", v.useLicenceNumber(), v.licenceNumber(),
                "art. 43.º", "ESPÉCIME");
        assertThat(t.indexOf("LISENSA UTILIZASAUN")).isLessThan(t.indexOf("LICENÇA DE UTILIZAÇÃO")); // Tetum first
        mvc.perform(get("/api/public/licences/" + v.useLicenceNumber()).with(anonymous()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("COMPLETED"))
                .andExpect(jsonPath("$.useLicenceNumber").value(v.useLicenceNumber()))
                .andExpect(jsonPath("$.holderInitials").value("A. M. X."))
                .andExpect(jsonPath("$.useLicenceSha256").value(licences.useLicence(id, ANA).sha256())); // archived at issue
    }

    @Test
    void art30_notStartedWithin90WorkingDays_isFlagged_thenMopDeclaresTheLapseWithReasons() throws Exception {
        UUID id = issued(null);
        assertThat(applications.find(id, ANA).works().worksMonths()).isEqualTo(12); // as the applicant stated
        assertThatThrownBy(() -> works.declareLapse(id, "Not started", TINA)).hasMessage("err.noLapseGround");

        clock.setDate("2027-04-30"); // more than 90 working days after the issue, holidays excluded
        ApplicationView v = applications.find(id, TINA);
        assertThat(v.clock().kind()).isEqualTo(ClockKind.START_WORKS);
        assertThat(v.clock().overdue()).isTrue();
        assertThat(v.works().lapseGround()).isTrue(); // flagged, nothing decided yet (owner's choice)
        assertThat(v.status()).isEqualTo(ApplicationStatus.LICENCE_ISSUED);

        assertThatThrownBy(() -> works.declareLapse(id, " ", TINA)).hasMessage("err.reasonRequired");
        assertThatThrownBy(() -> works.declareLapse(id, "Not started", ANA)).isInstanceOf(AccessDeniedException.class);
        v = works.declareLapse(id, "Works not started within 90 working days of issue", TINA);
        assertThat(v.status()).isEqualTo(ApplicationStatus.LAPSED);
        assertThat(v.clock()).isNull();
        assertThat(v.timeline()).filteredOn(e -> e.eventKey().equals("ev.lapseDeclared"))
                .extracting("article").containsExactly("DL 9/2022, art. 30.º");
        assertThatThrownBy(() -> works.start(id, ANA)).hasMessage("err.notStartable");
        mvc.perform(get("/api/public/licences/" + v.licenceNumber()).with(anonymous()))
                .andExpect(jsonPath("$.state").value("LAPSED"));
    }

    @Test
    void art30_stoppedForMoreThan30WorkingDays_isAGroundForLapse() {
        UUID id = issued(null);
        works.start(id, ANA);
        works.stop(id, null, ANA);
        assertThat(applications.find(id, TINA).works().lapseGround()).isFalse();

        clock.setDate("2026-12-31"); // 2026-11-03 + more than 30 working days
        ApplicationView v = applications.find(id, TINA);
        assertThat(v.clock().kind()).isEqualTo(ClockKind.WORKS_STOPPAGE);
        assertThat(v.clock().overdue()).isTrue();
        assertThat(v.works().lapseGround()).isTrue();

        v = works.declareLapse(id, "Works stopped since 3 Nov 2026", TINA);
        assertThat(v.status()).isEqualTo(ApplicationStatus.LAPSED);
    }
}
