package tl.elisensa.applications;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import tl.elisensa.clock.ClockState;

/** Request and response shapes of the applications API. */
public final class ApplicationDtos {

    private ApplicationDtos() {}

    public record CreateApplication(
            @NotBlank @Size(max = 200) String applicantName,
            @NotBlank @Size(max = 40) String applicantIdNumber,
            @NotBlank @Pattern(regexp = "[A-Z]{3}-[A-Z]{3}-\\d{5}") String parcelCadastralId,
            @NotBlank @Pattern(regexp = "new|extension|alteration|demolition|change-use") String workType,
            @NotBlank @Pattern(regexp = "residential|commercial|mixed|industrial|public") String buildingUse,
            @Min(1) int floors,
            @DecimalMin("1") BigDecimal grossAreaM2,
            @DecimalMin("0") BigDecimal costUsd,
            @Size(max = 2000) String description,
            /** Plot facts used by the eligibility table until the SNC cadastre integration exists. */
            boolean urban,
            boolean riskZone,
            boolean externalInfra,
            boolean envRisk,
            /** False: the owner's authorisation is required (art. 10(2)). Missing = true. */
            Boolean ownerIsApplicant,
            /** False: no land title yet; a cadastral survey declaration is required instead. Missing = true. */
            Boolean landTitled,
            /** Art. 25: planned works period in months (owner's choice: the applicant states it). Missing = default. */
            @Min(1) @Max(120) Integer worksMonths) {

        /** Shape before Sprint 6 (no works period). */
        public CreateApplication(String applicantName, String applicantIdNumber, String parcelCadastralId,
                                 String workType, String buildingUse, int floors, BigDecimal grossAreaM2,
                                 BigDecimal costUsd, String description, boolean urban, boolean riskZone,
                                 boolean externalInfra, boolean envRisk, Boolean ownerIsApplicant, Boolean landTitled) {
            this(applicantName, applicantIdNumber, parcelCadastralId, workType, buildingUse, floors, grossAreaM2,
                    costUsd, description, urban, riskZone, externalInfra, envRisk, ownerIsApplicant, landTitled, null);
        }

        /** Earlier shape (before Sprint 4b): applicant is the owner and the land is titled. */
        public CreateApplication(String applicantName, String applicantIdNumber, String parcelCadastralId,
                                 String workType, String buildingUse, int floors, BigDecimal grossAreaM2,
                                 BigDecimal costUsd, String description, boolean urban, boolean riskZone,
                                 boolean externalInfra, boolean envRisk) {
            this(applicantName, applicantIdNumber, parcelCadastralId, workType, buildingUse, floors, grossAreaM2,
                    costUsd, description, urban, riskZone, externalInfra, envRisk, true, true, null);
        }
    }

    public record CompletenessDecision(
            @NotBlank @Pattern(regexp = "COMPLETE|CORRECTIONS") String outcome,
            @Size(max = 2000) String note) {}

    /** Art. 13(4): approve the preliminary design, or refuse it with written reasons. */
    public record PreliminaryDecision(
            @NotBlank @Pattern(regexp = "APPROVE|REFUSE") String outcome,
            @Size(max = 2000) String note) {}

    /** Art. 16(1): the applicant's one request for more time. */
    public record ExtensionRequest(@NotBlank @Size(max = 2000) String reason) {}

    /** The technician's answer; {@code months} only when granted (maximum is configuration). */
    public record ExtensionDecision(boolean grant, @Min(1) Integer months, @Size(max = 2000) String note) {}

    /** Technician's proposal (art. 20) or the Director-General's decision on the licence. */
    public record LicenceDecision(
            @NotBlank @Pattern(regexp = "APPROVE|REFUSE") String outcome,
            @Size(max = 2000) String note,
            /** Technician's proposal only: changes the works period stated by the applicant (art. 25). */
            @Min(1) @Max(120) Integer worksMonths) {

        public LicenceDecision(String outcome, String note) {
            this(outcome, note, null);
        }
    }

    /** Art. 30: why the works stopped (optional, shown to MOP). */
    public record WorksStop(@Size(max = 2000) String reason) {}

    /** Art. 38: date of the final inspection and who inspects; the date must be at least 15 working days ahead. */
    public record InspectionSchedule(@NotNull LocalDate date, @NotBlank @Size(max = 500) String committee) {}

    /** Art. 39: the inspection result; corrections need written reasons. */
    public record InspectionResult(@NotBlank @Pattern(regexp = "APPROVED|CORRECTIONS") String outcome,
                                   @Size(max = 2000) String note) {}

    /** Art. 30: MOP declares the licence lapsed, with written reasons. */
    public record LapseDeclaration(@NotBlank @Size(max = 2000) String note) {}

    public record InspectionView(LocalDate requestedOn, LocalDate scheduledFor, String committee, String result,
                                 String note, LocalDate decidedOn) {}

    /**
     * Works stage (arts. 25, 28, 30, 38). {@code lapseGround}: MOP may declare the licence lapsed now
     * (works not started in 90 working days, or stopped for more than 30).
     */
    public record WorksView(Integer worksMonths, LocalDate startedOn, LocalDate stoppedOn, boolean lapseGround,
                            /** Art. 30: the one extension of the works period, if asked for. */
                            ExtensionView extension,
                            InspectionView inspection) {}

    public record ExtensionView(LocalDate requestedOn, String reason, LocalDate decidedOn, Boolean granted,
                                Integer grantedMonths, String note) {}

    public record TimelineEntry(Instant at, String actor, String eventKey, String note, String article) {}

    public record ApplicationView(
            UUID id,
            String reference,
            String applicantName,
            String parcelCadastralId,
            String workType,
            String buildingUse,
            int floors,
            BigDecimal grossAreaM2,
            BigDecimal costUsd,
            String description,
            String regime,
            ApplicationStatus status,
            LocalDate createdOn,
            LocalDate submittedOn,
            ClockState clock,
            ExtensionView extension,
            /** Set when the licence is issued (art. 26). */
            String licenceNumber,
            LocalDate licenceIssuedOn,
            WorksView works,
            /** Set when the use licence is issued (art. 43). */
            String useLicenceNumber,
            LocalDate useLicenceIssuedOn,
            /** Legal settings version of this case (ADR 0016); null while a draft = the current settings. */
            Integer rulesVersion,
            /** Q1: a simplified case that goes straight to the licence decision (consultations happen there). */
            boolean directLicence,
            /** Law 1/2025 art. 4: the stop order holding these works, if any. */
            String embargoReference,
            LocalDate embargoedOn,
            List<TimelineEntry> timeline) {}

    public record QueueItem(
            UUID id,
            String reference,
            String applicantName,
            String parcelCadastralId,
            String workType,
            String buildingUse,
            int floors,
            BigDecimal grossAreaM2,
            ApplicationStatus status,
            ClockState clock) {}
}
