package tl.elisensa.enforcement;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** A fine (DL 9/2022 art. 46) within the legal range of its offence, frozen on the fine when it is issued. */
@Entity
@Table(name = "fine")
public class Fine {

    public enum Status { ISSUED, PAID, CONTESTED }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    private UUID caseId;
    @Enumerated(EnumType.STRING)
    private Offence offence;
    private boolean company;
    private BigDecimal minUsd;
    private BigDecimal maxUsd;
    private BigDecimal amountUsd;
    private String offenderName;
    private String reasons;
    private LocalDate issuedOn;
    private String issuedBy;
    @Enumerated(EnumType.STRING)
    private Status status = Status.ISSUED;
    private LocalDate paidOn;
    private String confirmedBy;
    /** Printed on the fine notice; the bank or Treasury receipt must carry it. */
    private String paymentReference;

    @Version
    private long version;

    protected Fine() {}

    Fine(UUID caseId, Offence offence, boolean company, BigDecimal amountUsd, String offenderName, String reasons,
         LocalDate issuedOn, String issuedBy, String paymentReference) {
        this.paymentReference = paymentReference;
        this.caseId = caseId;
        this.offence = offence;
        this.company = company;
        this.minUsd = offence.min(company);
        this.maxUsd = offence.max(company);
        this.amountUsd = amountUsd;
        this.offenderName = offenderName;
        this.reasons = reasons;
        this.issuedOn = issuedOn;
        this.issuedBy = issuedBy;
    }

    void paid(LocalDate on, String by) {
        status = Status.PAID;
        paidOn = on;
        confirmedBy = by;
    }

    void contested() { status = Status.CONTESTED; }

    public UUID getId() { return id; }
    public UUID getCaseId() { return caseId; }
    public Offence getOffence() { return offence; }
    public boolean isCompany() { return company; }
    public BigDecimal getMinUsd() { return minUsd; }
    public BigDecimal getMaxUsd() { return maxUsd; }
    public BigDecimal getAmountUsd() { return amountUsd; }
    public String getOffenderName() { return offenderName; }
    public String getReasons() { return reasons; }
    public LocalDate getIssuedOn() { return issuedOn; }
    public Status getStatus() { return status; }
    public LocalDate getPaidOn() { return paidOn; }
    public String getPaymentReference() { return paymentReference; }
}
