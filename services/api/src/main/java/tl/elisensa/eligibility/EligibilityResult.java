package tl.elisensa.eligibility;

import java.util.List;

/**
 * @param outcome  EXEMPT | PUBLIC_OPINION | SIMPLIFIED | FULL | NOT_ALLOWED
 * @param reasonKey translation key explaining the outcome, with its article
 * @param checks   the five simplified-regime conditions of art. 11, for display
 */
public record EligibilityResult(String outcome, String reasonKey, List<Check> checks) {
    public record Check(String key, boolean ok) {}
}
