package tl.elisensa.applications;

/** Statuses follow the stages of DL 9/2022 (arts. 10–43). Changed only by the licensing workflow. */
public enum ApplicationStatus {
    DRAFT,
    SUBMITTED,            // completeness check, art. 13(2)
    WAITING_APPLICANT,    // corrections requested, MOP clock paused, art. 13(3)
    CONSULTATIONS,        // external opinions, art. 15
    PRELIM_APPROVED,      // technical designs due, art. 16
    TECH_REVIEW,          // licence decision, arts. 20–22
    LICENCE_APPROVED,     // pay fees and collect licence, arts. 21(3), 24, 26
    LICENCE_ISSUED,       // works may start, arts. 27, 30
    WORKS,                // art. 28
    INSPECTION_REQUESTED, // arts. 38–39
    INSPECTION_APPROVED,  // use licence due within 30 working days, art. 43
    COMPLETED,            // use licence issued, art. 43
    REFUSED,
    ARCHIVED,             // technical designs not sent after the last notice (art. 16(1); legal setting, question 6)
    LAPSED,
    EMBARGOED             // Law 1/2025, art. 4
}
