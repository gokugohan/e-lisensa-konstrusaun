package tl.elisensa.applications;

import tl.elisensa.rules.RuleSet;

/**
 * Whether the external opinions allow the preliminary decision now (DL 9/2022 arts. 13(4), 15; question 4 for MOP).
 * Implemented by the consultation module, so applications does not depend on it.
 */
public interface OpinionsGate {

    /** Throws IllegalStateException with an error key when the settings forbid this decision now. */
    void requireDecidable(Application a, RuleSet rules, String outcome);
}
