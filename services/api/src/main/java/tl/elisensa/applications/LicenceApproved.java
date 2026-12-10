package tl.elisensa.applications;

import java.util.UUID;

/** Published when the Director-General approves the licence (art. 20); the fees module issues the fee notice. */
public record LicenceApproved(UUID applicationId) {}
