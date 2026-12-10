package tl.elisensa.fees;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.flowable.dmn.api.DmnDecisionService;
import org.springframework.context.event.EventListener;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tl.elisensa.applications.Application;
import tl.elisensa.applications.ApplicationService;
import tl.elisensa.applications.ApplicationStatus;
import tl.elisensa.applications.LicenceApproved;
import tl.elisensa.applications.SubmissionDocuments;
import tl.elisensa.audit.AuditService;
import tl.elisensa.clock.LegalClockService;
import tl.elisensa.security.Caller;

/**
 * Fees, guarantee and payment before the licence document (DL 9/2022 arts. 21(3), 24, 26).
 * Payment is made at the bank or Treasury; the applicant uploads the receipt and declares it; an MOP officer checks
 * it and confirms or rejects with reasons. A payment gateway can replace the confirmation later.
 */
@Service
public class FeeService {

    /** Art. 24: guarantee of 5% of the cost of works when the cost is above US$100,000. Set by the law itself. */
    static final BigDecimal GUARANTEE_THRESHOLD = new BigDecimal("100000");
    static final BigDecimal GUARANTEE_RATE = new BigDecimal("0.05");
    private static final String ART_24 = "DL 9/2022, art. 24.º";

    public record FeeNoticeView(String paymentReference, Map<String, BigDecimal> items, BigDecimal totalUsd,
                                BigDecimal guaranteeUsd, boolean illustrative, java.time.LocalDate issuedOn,
                                java.time.LocalDate declaredOn, java.time.LocalDate confirmedOn, String rejectedNote) {}

    private final FeeNoticeRepository notices;
    private final ApplicationService applications;
    private final SubmissionDocuments documents;
    private final DmnDecisionService decisions;
    private final LegalClockService clocks;
    private final AuditService audit;

    public FeeService(FeeNoticeRepository notices, ApplicationService applications, SubmissionDocuments documents,
                      DmnDecisionService decisions, LegalClockService clocks, AuditService audit) {
        this.notices = notices;
        this.applications = applications;
        this.documents = documents;
        this.decisions = decisions;
        this.clocks = clocks;
        this.audit = audit;
    }

    /** Freezes the fee notice when the licence is approved (same transaction as the approval). */
    @EventListener
    @Transactional
    public void onLicenceApproved(LicenceApproved event) {
        Application a = applications.byId(event.applicationId());
        Map<String, BigDecimal> items = fees(a);
        FeeNotice n = notices.save(new FeeNotice(a.getId(), "MOP-" + a.getReference(), items, guarantee(a.getCostUsd()),
                true, clocks.today()));
        audit.record(a.getId(), "system", "ev.feeNotice", "US$ " + n.getTotalUsd().toPlainString(), "DL 9/2022, art. 29.º");
    }

    @Transactional(readOnly = true)
    public FeeNoticeView notice(UUID applicationId, Caller caller) {
        applications.requireReadable(applicationId, caller);
        return view(notice(applicationId));
    }

    /** The applicant says the fees (and guarantee) are paid; the receipt must be uploaded first (stage 3). */
    @Transactional
    public FeeNoticeView declarePaid(UUID applicationId, Caller caller) {
        Application a = applications.requireOwner(applicationId, caller);
        if (a.getStatus() != ApplicationStatus.LICENCE_APPROVED) throw new IllegalStateException("err.notPayable");
        FeeNotice n = notice(applicationId);
        if (n.getDeclaredOn() != null || n.getConfirmedOn() != null) throw new IllegalStateException("err.paymentAlreadyDeclared");
        documents.requireComplete(a, a.getRegime(), 3);
        n.declare(clocks.today());
        applications.completeStep(a, "payFees", Map.of());
        audit.record(applicationId, caller.actor(), "ev.paymentDeclared", n.getPaymentReference(), ART_24);
        return view(n);
    }

    /** MOP checks the receipt: confirm, or reject with reasons (the applicant then pays or uploads again). */
    @Transactional
    public FeeNoticeView decidePayment(UUID applicationId, boolean confirm, String note, Caller caller) {
        if (!caller.technician()) throw new AccessDeniedException("err.forbidden");
        Application a = applications.byId(applicationId);
        FeeNotice n = notice(applicationId);
        if (n.getDeclaredOn() == null || n.getConfirmedOn() != null) throw new IllegalStateException("err.noPaymentToCheck");
        String reasons = note == null || note.isBlank() ? null : note.strip();
        if (confirm) {
            n.confirm(caller.subject(), clocks.today());
        } else {
            if (reasons == null) throw new IllegalArgumentException("err.reasonRequired");
            n.reject(reasons);
            audit.record(applicationId, caller.actor(), "ev.paymentRejected", reasons, ART_24);
        }
        applications.completeStep(a, "confirmPayment", Map.of("paymentOk", confirm));
        return view(n);
    }

    // ---- helpers -----------------------------------------------------------------------------

    private Map<String, BigDecimal> fees(Application a) {
        List<Map<String, Object>> rows = decisions.createExecuteDecisionBuilder()
                .decisionKey("fees")
                .variables(Map.of("regime", a.getRegime(), "buildingUse", a.getBuildingUse()))
                .execute();
        Map<String, BigDecimal> items = new LinkedHashMap<>();
        for (Map<String, Object> r : rows) {
            BigDecimal amount = num(r.get("fixed")).add(num(r.get("perM2")).multiply(a.getGrossAreaM2()));
            amount = amount.max(num(r.get("minimum"))).setScale(2, RoundingMode.HALF_UP);
            items.merge((String) r.get("item"), amount, BigDecimal::add);
        }
        return items;
    }

    static BigDecimal guarantee(BigDecimal costUsd) {
        return costUsd.compareTo(GUARANTEE_THRESHOLD) > 0
                ? costUsd.multiply(GUARANTEE_RATE).setScale(2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(2);
    }

    private static BigDecimal num(Object o) {
        return o == null ? BigDecimal.ZERO : new BigDecimal(o.toString());
    }

    private FeeNotice notice(UUID applicationId) {
        return notices.findById(applicationId).orElseThrow(() -> new NoSuchElementException("err.noFeeNotice"));
    }

    private static FeeNoticeView view(FeeNotice n) {
        // Sorted by item, so screens and receipts always list the fees in the same order.
        return new FeeNoticeView(n.getPaymentReference(), new java.util.TreeMap<>(n.getItems()), n.getTotalUsd(), n.getGuaranteeUsd(),
                n.isIllustrative(), n.getIssuedOn(), n.getDeclaredOn(), n.getConfirmedOn(), n.getRejectedNote());
    }
}
