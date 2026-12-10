package tl.elisensa.applications;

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

/**
 * A construction licence application. Status setters are package-private on purpose:
 * only {@link ApplicationService} (called by the workflow) may change the status.
 */
@Entity
@Table(name = "application")
public class Application {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    /** Human reference shown on screens and documents, e.g. LC-2026-0143. */
    private String reference;

    /** Opaque Keycloak subject of the creator; scopes what an applicant may see. */
    private String ownerSubject;

    private String applicantName;
    private String applicantIdNumber;
    private String parcelCadastralId;
    private String workType;
    private String buildingUse;
    private int floors;
    private BigDecimal grossAreaM2;
    private BigDecimal costUsd;
    private String description;

    /** Facts that decide eligibility (arts. 4, 6, 7, 11) and the required documents (arts. 10(2), 17). */
    private boolean urban;
    private boolean riskZone;
    private boolean externalInfra;
    private boolean envRisk;
    private boolean ownerIsApplicant = true;
    private boolean landTitled = true;

    /** SIMPLIFIED | FULL, from the eligibility table at submission. */
    private String regime;

    @Enumerated(EnumType.STRING)
    private ApplicationStatus status = ApplicationStatus.DRAFT;

    private LocalDate createdOn;
    private LocalDate submittedOn;
    private String processInstanceId;

    /** Given when MOP issues the licence document (art. 26). */
    private String licenceNumber;
    private LocalDate licenceIssuedOn;

    /** Art. 25: works period in months, stated by the applicant, changeable in the technician's proposal. */
    private Integer worksMonths;
    /** Art. 30: works must start within 90 working days of issue and not stop for more than 30. */
    private LocalDate worksStartedOn;
    private LocalDate worksStoppedOn;
    /** Art. 43: use licence, issued after the final inspection approves the works. */
    private String useLicenceNumber;
    private LocalDate useLicenceIssuedOn;

    /** Law 1/2025 art. 4: the stop order holding these works (enforcement case reference), if any. */
    private String embargoReference;
    private LocalDate embargoedOn;

    /** Legal settings version in force at submission (ADR 0016); null while a draft. */
    private Integer rulesVersion;

    @Version
    private long version;

    protected Application() {}

    public Application(String reference, String ownerSubject, String applicantName, String applicantIdNumber, String parcelCadastralId,
                       String workType, String buildingUse, int floors, BigDecimal grossAreaM2, BigDecimal costUsd,
                       String description, LocalDate createdOn) {
        this.reference = reference;
        this.ownerSubject = ownerSubject;
        this.applicantName = applicantName;
        this.applicantIdNumber = applicantIdNumber;
        this.parcelCadastralId = parcelCadastralId;
        this.workType = workType;
        this.buildingUse = buildingUse;
        this.floors = floors;
        this.grossAreaM2 = grossAreaM2;
        this.costUsd = costUsd;
        this.description = description;
        this.createdOn = createdOn;
    }

    void issueLicence(String number, LocalDate on) {
        this.licenceNumber = number;
        this.licenceIssuedOn = on;
    }

    void setWorksMonths(Integer months) { this.worksMonths = months; }
    void freezeRules(int version) { this.rulesVersion = version; }
    void embargo(String reference, LocalDate on) { this.embargoReference = reference; this.embargoedOn = on; }
    void liftEmbargo() { this.embargoReference = null; this.embargoedOn = null; }
    public String getEmbargoReference() { return embargoReference; }
    public LocalDate getEmbargoedOn() { return embargoedOn; }
    public Integer getRulesVersion() { return rulesVersion; }
    void startWorks(LocalDate on) { this.worksStartedOn = on; }
    void stopWorks(LocalDate on) { this.worksStoppedOn = on; }
    void resumeWorks() { this.worksStoppedOn = null; }

    void issueUseLicence(String number, LocalDate on) {
        this.useLicenceNumber = number;
        this.useLicenceIssuedOn = on;
    }

    public Integer getWorksMonths() { return worksMonths; }
    public LocalDate getWorksStartedOn() { return worksStartedOn; }
    public LocalDate getWorksStoppedOn() { return worksStoppedOn; }
    public String getUseLicenceNumber() { return useLicenceNumber; }
    public LocalDate getUseLicenceIssuedOn() { return useLicenceIssuedOn; }
    public String getLicenceNumber() { return licenceNumber; }
    public LocalDate getLicenceIssuedOn() { return licenceIssuedOn; }

    void recordFacts(boolean urban, boolean riskZone, boolean externalInfra, boolean envRisk,
                     boolean ownerIsApplicant, boolean landTitled) {
        this.urban = urban;
        this.riskZone = riskZone;
        this.externalInfra = externalInfra;
        this.envRisk = envRisk;
        this.ownerIsApplicant = ownerIsApplicant;
        this.landTitled = landTitled;
    }

    public boolean isUrban() { return urban; }
    public boolean isRiskZone() { return riskZone; }
    public boolean isExternalInfra() { return externalInfra; }
    public boolean isEnvRisk() { return envRisk; }
    public boolean isOwnerIsApplicant() { return ownerIsApplicant; }
    public boolean isLandTitled() { return landTitled; }
    public UUID getId() { return id; }
    public String getReference() { return reference; }
    public String getOwnerSubject() { return ownerSubject; }
    public String getApplicantName() { return applicantName; }
    public String getApplicantIdNumber() { return applicantIdNumber; }
    public String getParcelCadastralId() { return parcelCadastralId; }
    public String getWorkType() { return workType; }
    public String getBuildingUse() { return buildingUse; }
    public int getFloors() { return floors; }
    public BigDecimal getGrossAreaM2() { return grossAreaM2; }
    public BigDecimal getCostUsd() { return costUsd; }
    public String getDescription() { return description; }
    public String getRegime() { return regime; }
    public ApplicationStatus getStatus() { return status; }
    public LocalDate getCreatedOn() { return createdOn; }
    public LocalDate getSubmittedOn() { return submittedOn; }
    public String getProcessInstanceId() { return processInstanceId; }

    void markSubmitted(LocalDate on, String regime) {
        if (status != ApplicationStatus.DRAFT) throw new IllegalStateException("err.notDraft");
        this.submittedOn = on;
        this.regime = regime;
    }

    void linkProcess(String processInstanceId) {
        this.processInstanceId = processInstanceId;
    }

    void moveTo(ApplicationStatus next) {
        this.status = next;
    }
}
