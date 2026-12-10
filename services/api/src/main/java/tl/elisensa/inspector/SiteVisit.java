package tl.elisensa.inspector;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * A site visit recorded by an inspector (DL 9/2022 arts. 37-39; Law 1/2025 art. 4), possibly offline on the phone.
 * The id comes from the phone, so a visit synced twice is stored once. The location is evidence the inspector was on
 * site; it is shown to MOP staff only, never on public pages (rule 6).
 */
@Entity
@Table(name = "site_visit")
public class SiteVisit {

    @Id
    private UUID id;
    private UUID applicationId;
    private UUID enforcementCaseId;
    private String parcelCadastralId;
    private String inspector;
    private Instant visitedAt;
    private Instant receivedAt;
    private BigDecimal latitude;
    private BigDecimal longitude;
    @jakarta.persistence.Column(name = "accuracy_m")
    private Integer accuracyM;
    private String checklist;
    private String notes;

    protected SiteVisit() {}

    SiteVisit(UUID id, UUID applicationId, UUID enforcementCaseId, String parcelCadastralId, String inspector,
              Instant visitedAt, Instant receivedAt, BigDecimal latitude, BigDecimal longitude, Integer accuracyM,
              String checklist, String notes) {
        this.id = id;
        this.applicationId = applicationId;
        this.enforcementCaseId = enforcementCaseId;
        this.parcelCadastralId = parcelCadastralId;
        this.inspector = inspector;
        this.visitedAt = visitedAt;
        this.receivedAt = receivedAt;
        this.latitude = latitude;
        this.longitude = longitude;
        this.accuracyM = accuracyM;
        this.checklist = checklist;
        this.notes = notes;
    }

    void linkEnforcement(UUID caseId) { this.enforcementCaseId = caseId; }

    public UUID getId() { return id; }
    public UUID getApplicationId() { return applicationId; }
    public UUID getEnforcementCaseId() { return enforcementCaseId; }
    public String getParcelCadastralId() { return parcelCadastralId; }
    public String getInspector() { return inspector; }
    public Instant getVisitedAt() { return visitedAt; }
    public Instant getReceivedAt() { return receivedAt; }
    public BigDecimal getLatitude() { return latitude; }
    public BigDecimal getLongitude() { return longitude; }
    public Integer getAccuracyM() { return accuracyM; }
    String getChecklist() { return checklist; }
    public String getNotes() { return notes; }
}
