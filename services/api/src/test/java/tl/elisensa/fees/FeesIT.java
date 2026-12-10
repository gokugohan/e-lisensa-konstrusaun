package tl.elisensa.fees;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.UUID;
import org.flowable.engine.ManagementService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.access.AccessDeniedException;
import tl.elisensa.applications.ApplicationDtos.ApplicationView;
import tl.elisensa.applications.ApplicationDtos.CompletenessDecision;
import tl.elisensa.applications.ApplicationDtos.CreateApplication;
import tl.elisensa.applications.ApplicationDtos.LicenceDecision;
import tl.elisensa.applications.ApplicationDtos.PreliminaryDecision;
import tl.elisensa.applications.ApplicationService;
import tl.elisensa.applications.ApplicationStatus;
import tl.elisensa.applications.LicenceStageService;
import tl.elisensa.clock.ClockKind;
import tl.elisensa.documents.ChecklistService;
import tl.elisensa.security.Caller;
import tl.elisensa.shared.MissingDocumentsException;
import tl.elisensa.support.TestFiles;

/** Sprint 5a: fees and guarantee (DL 9/2022 arts. 24, 29), payment, licence issue (art. 26), lapse (art. 30). */
@SpringBootTest
@Import({TestFiles.class, tl.elisensa.support.Postgres.class})
class FeesIT {


    static final Caller ANA = Caller.applicant("sub-ana");
    static final Caller TINA = Caller.technician("sub-tina");
    static final Caller DG = Caller.director("sub-dg");

    @Autowired ApplicationService applications;
    @Autowired LicenceStageService stage;
    @Autowired FeeService fees;
    @Autowired ChecklistService checklists;
    @Autowired ManagementService management;
    @Autowired TestFiles.Docs docs;

    /** Full regime, all the way to the Director-General's approval (art. 20). */
    private UUID approved(String use, String area, String cost) {
        UUID id = applications.createDraft(new CreateApplication("Ana Maria Ximenes", "BI-0061 4420", "DIL-CRR-04117",
                "new", use, 2, new BigDecimal(area), new BigDecimal(cost), null, true, false, false, false), ANA).id();
        docs.complete(id, ANA, 1);
        applications.submit(id, null, ANA);
        applications.decideCompleteness(id, new CompletenessDecision("COMPLETE", "OK"), TINA);
        applications.decidePreliminary(id, new PreliminaryDecision("APPROVE", "OK"), TINA);
        docs.complete(id, ANA, 2);
        stage.submitTechnicalDesigns(id, ANA);
        stage.proposeLicence(id, new LicenceDecision("APPROVE", "OK"), TINA);
        ApplicationView v = stage.decideLicence(id, new LicenceDecision("APPROVE", "OK"), DG);
        assertThat(v.status()).isEqualTo(ApplicationStatus.LICENCE_APPROVED);
        return id;
    }

    @Test
    void art29_feeNoticeIsFrozenAtApproval_andMarkedIllustrative() {
        UUID id = approved("residential", "150", "40000");
        var n = fees.notice(id, ANA);
        assertThat(n.illustrative()).isTrue();
        assertThat(n.items()).containsEntry("appraisal", new BigDecimal("25.00"))
                .containsEntry("licence", new BigDecimal("225.00"))   // 150 m2 x US$1.50
                .containsEntry("inspection", new BigDecimal("40.00"));
        assertThat(n.totalUsd()).isEqualByComparingTo("290");
        assertThat(n.guaranteeUsd()).isEqualByComparingTo("0");
        assertThat(n.paymentReference()).startsWith("MOP-LC-");
        assertThat(applications.find(id, ANA).timeline()).extracting("eventKey").contains("ev.feeNotice");
    }

    @Test
    void art24_worksAbove100000_needA5PercentGuarantee() {
        UUID id = approved("commercial", "100", "200000");
        var n = fees.notice(id, ANA);
        assertThat(n.items()).containsEntry("licence", new BigDecimal("300.00")); // 100 m2 x US$3
        assertThat(n.guaranteeUsd()).isEqualByComparingTo("10000");              // 5% of 200,000
        var a = applications.requireOwner(id, ANA);
        assertThat(checklists.checklist(a, a.getRegime())).filteredOn(i -> i.stage() == 3)
                .extracting(ChecklistService.Item::kind).containsExactlyInAnyOrder("paymentReceipt", "bankGuarantee");
    }

    @Test
    void art24_26_receiptFirst_MOPConfirms_thenIssuesTheLicence() {
        UUID id = approved("residential", "150", "40000");
        assertThatThrownBy(() -> fees.declarePaid(id, ANA))
                .isInstanceOfSatisfying(MissingDocumentsException.class, e -> assertThat(e.missing()).containsExactly("paymentReceipt"));
        docs.complete(id, ANA, 3);
        assertThat(fees.declarePaid(id, ANA).declaredOn()).isNotNull();
        assertThatThrownBy(() -> fees.declarePaid(id, ANA))
                .isInstanceOf(IllegalStateException.class).hasMessage("err.paymentAlreadyDeclared");
        assertThatThrownBy(() -> fees.decidePayment(id, true, null, ANA)).isInstanceOf(AccessDeniedException.class);

        // Wrong receipt: rejected with reasons, the applicant declares again.
        assertThatThrownBy(() -> fees.decidePayment(id, false, " ", TINA))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("err.reasonRequired");
        var rejected = fees.decidePayment(id, false, "Receipt amount does not match", TINA);
        assertThat(rejected.rejectedNote()).isEqualTo("Receipt amount does not match");
        assertThat(rejected.declaredOn()).isNull();
        fees.declarePaid(id, ANA);

        var confirmed = fees.decidePayment(id, true, null, TINA);
        assertThat(confirmed.confirmedOn()).isNotNull();
        ApplicationView paid = applications.find(id, TINA);
        assertThat(paid.clock().kind()).isEqualTo(ClockKind.ISSUE_LICENCE); // art. 26: 20 working days
        assertThat(paid.clock().limit()).isEqualTo(20);

        assertThatThrownBy(() -> stage.issueLicence(id, ANA)).isInstanceOf(AccessDeniedException.class);
        ApplicationView issued = stage.issueLicence(id, TINA);
        assertThat(issued.status()).isEqualTo(ApplicationStatus.LICENCE_ISSUED);
        assertThat(issued.licenceNumber()).matches("LIC-\\d{4}-\\d{4}");
        assertThat(issued.clock().kind()).isEqualTo(ClockKind.START_WORKS); // art. 30: 90 working days
        assertThat(issued.timeline()).extracting("eventKey")
                .contains("ev.paymentDeclared", "ev.paymentRejected", "ev.paid", "ev.licenceIssued");
    }

    @Test
    void art30_notCollectedWithinOneYear_theLicenceLapses() throws InterruptedException {
        UUID id = approved("residential", "150", "40000");
        String pid = applications.byId(id).getProcessInstanceId();
        var timer = management.createTimerJobQuery().processInstanceId(pid).list().stream()
                .filter(j -> "collectDue".equals(j.getElementId())).findFirst().orElseThrow();

        management.moveTimerToExecutableJob(timer.getId()); // as if the year had passed; the engine runs it
        for (int i = 0; i < 75 && applications.find(id, ANA).status() != ApplicationStatus.LAPSED; i++) Thread.sleep(200);

        ApplicationView v = applications.find(id, ANA);
        assertThat(v.status()).isEqualTo(ApplicationStatus.LAPSED);
        assertThat(v.clock()).isNull();
        assertThat(v.timeline()).filteredOn(e -> e.eventKey().equals("ev.lapsed"))
                .extracting("article").containsExactly("DL 9/2022, art. 30.º");
        assertThatThrownBy(() -> fees.declarePaid(id, ANA)).isInstanceOf(IllegalStateException.class);
    }
}
