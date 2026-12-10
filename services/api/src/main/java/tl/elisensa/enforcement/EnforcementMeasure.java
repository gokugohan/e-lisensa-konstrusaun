package tl.elisensa.enforcement;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** A measure ordered after a stop order (Law 1/2025 arts. 6(3), 9-13). */
@Entity
@Table(name = "enforcement_measure")
public class EnforcementMeasure {

    /** With its article; the rules for each are in EnforcementService.orderMeasure. */
    public enum Kind {
        SITE_SEALING("6.º(3)"),
        COERCIVE_DEMOLITION("9.º"),
        EVICTION("11.º"),
        CESSATION_OF_USE("12.º"),
        TRANSITIONAL_STAY("13.º(4)");

        final String article;

        Kind(String article) { this.article = article; }
    }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    private UUID caseId;
    @Enumerated(EnumType.STRING)
    private Kind kind;
    private LocalDate orderedOn;
    private LocalDate effectiveOn;
    private LocalDate dueOn;
    private String reasons;
    private String options;
    private BigDecimal costsUsd;
    private LocalDate costsDueOn;
    private String orderedBy;

    protected EnforcementMeasure() {}

    EnforcementMeasure(UUID caseId, Kind kind, LocalDate orderedOn, LocalDate effectiveOn, LocalDate dueOn, String reasons,
                       String options, String orderedBy) {
        this.caseId = caseId;
        this.kind = kind;
        this.orderedOn = orderedOn;
        this.effectiveOn = effectiveOn;
        this.dueOn = dueOn;
        this.reasons = reasons;
        this.options = options;
        this.orderedBy = orderedBy;
    }

    void costs(BigDecimal amount, LocalDate dueOn) {
        this.costsUsd = amount;
        this.costsDueOn = dueOn;
    }

    public UUID getId() { return id; }
    public UUID getCaseId() { return caseId; }
    public Kind getKind() { return kind; }
    public LocalDate getOrderedOn() { return orderedOn; }
    public LocalDate getEffectiveOn() { return effectiveOn; }
    public LocalDate getDueOn() { return dueOn; }
    public String getReasons() { return reasons; }
    public String getOptions() { return options; }
    public BigDecimal getCostsUsd() { return costsUsd; }
    public LocalDate getCostsDueOn() { return costsDueOn; }
}
