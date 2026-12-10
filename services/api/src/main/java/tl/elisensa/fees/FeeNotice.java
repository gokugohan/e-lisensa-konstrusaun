package tl.elisensa.fees;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * What the applicant must pay before the licence document is issued (DL 9/2022 arts. 21(3), 24, 26), frozen when
 * the licence is approved. Amounts are illustrative until MOP approves the fee schedule (art. 29).
 */
@Entity
@Table(name = "fee_notice")
public class FeeNotice {

    @Id
    private UUID applicationId;

    private String paymentReference;
    private BigDecimal totalUsd;
    private BigDecimal guaranteeUsd;
    private boolean illustrative;
    private LocalDate issuedOn;
    private LocalDate declaredOn;
    private LocalDate confirmedOn;
    private String confirmedBy;
    private String rejectedNote;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "fee_item", joinColumns = @JoinColumn(name = "application_id"))
    @MapKeyColumn(name = "item")
    @Column(name = "amount_usd")
    private Map<String, BigDecimal> items = new LinkedHashMap<>();

    @Version
    private long version;

    protected FeeNotice() {}

    FeeNotice(UUID applicationId, String paymentReference, Map<String, BigDecimal> items, BigDecimal guaranteeUsd,
              boolean illustrative, LocalDate issuedOn) {
        this.applicationId = applicationId;
        this.paymentReference = paymentReference;
        this.items.putAll(items);
        this.totalUsd = items.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        this.guaranteeUsd = guaranteeUsd;
        this.illustrative = illustrative;
        this.issuedOn = issuedOn;
    }

    void declare(LocalDate on) {
        declaredOn = on;
        rejectedNote = null;
    }

    void confirm(String by, LocalDate on) {
        confirmedBy = by;
        confirmedOn = on;
    }

    void reject(String note) {
        rejectedNote = note;
        declaredOn = null;
    }

    public UUID getApplicationId() { return applicationId; }
    public String getPaymentReference() { return paymentReference; }
    public BigDecimal getTotalUsd() { return totalUsd; }
    public BigDecimal getGuaranteeUsd() { return guaranteeUsd; }
    public boolean isIllustrative() { return illustrative; }
    public LocalDate getIssuedOn() { return issuedOn; }
    public LocalDate getDeclaredOn() { return declaredOn; }
    public LocalDate getConfirmedOn() { return confirmedOn; }
    public String getRejectedNote() { return rejectedNote; }
    public Map<String, BigDecimal> getItems() { return items; }
}
