package tl.elisensa.eligibility;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** Answers from the "Do I need a licence?" check. Plot facts (urban, risk) are filled in from the cadastre when known. */
public record EligibilityRequest(
        @NotBlank @Pattern(regexp = "new|extension|alteration|demolition|change-use|maintenance|interior") String workType,
        boolean riskZone,
        boolean publicEntity,
        boolean urban,
        boolean traditionalSingleFamily,
        @Min(0) double costUsd,
        boolean externalInfra,
        @Min(1) int floors,
        boolean envRisk,
        @Min(0) double areaM2) {}
