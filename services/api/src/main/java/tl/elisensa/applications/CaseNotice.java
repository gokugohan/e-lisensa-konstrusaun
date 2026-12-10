package tl.elisensa.applications;

import java.util.Map;
import java.util.UUID;

/**
 * Published when something happens that a person should hear about (e.g. the inspection date, art. 38). The
 * notifications module turns it into a notice for the case's holder. {@code params}: no personal data (rule 6).
 */
public record CaseNotice(UUID applicationId, String messageKey, Map<String, String> params) {}
