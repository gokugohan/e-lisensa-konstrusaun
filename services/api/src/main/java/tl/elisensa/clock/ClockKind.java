package tl.elisensa.clock;

/**
 * Legal deadlines of DL 9/2022. Limits are in working days (art. 54) unless {@link Unit#MONTHS}.
 * Every clock names its article so screens, alerts and audit can cite it.
 */
public enum ClockKind {
    COMPLETENESS_CHECK(30, Unit.WORKING_DAYS, Owner.ADMINISTRATION, "DL 9/2022, art. 13.º(2)"),
    APPLICANT_CORRECTIONS(30, Unit.WORKING_DAYS, Owner.APPLICANT, "DL 9/2022, art. 13.º(3)"),
    EXTERNAL_OPINION(30, Unit.WORKING_DAYS, Owner.EXTERNAL_BODY, "DL 9/2022, art. 15.º(3)"),
    PRELIMINARY_DECISION(90, Unit.WORKING_DAYS, Owner.ADMINISTRATION, "DL 9/2022, art. 13.º(4)"),
    TECHNICAL_DESIGNS(6, Unit.MONTHS, Owner.APPLICANT, "DL 9/2022, art. 16.º(1)"),
    LICENCE_DECISION(120, Unit.WORKING_DAYS, Owner.ADMINISTRATION, "DL 9/2022, art. 22.º(6)"),
    COLLECT_LICENCE(12, Unit.MONTHS, Owner.APPLICANT, "DL 9/2022, art. 21.º(3)"),
    ISSUE_LICENCE(20, Unit.WORKING_DAYS, Owner.ADMINISTRATION, "DL 9/2022, art. 26.º"),
    START_WORKS(90, Unit.WORKING_DAYS, Owner.APPLICANT, "DL 9/2022, art. 30.º"),
    /** Art. 25: the works period set in the licence; the limit is the case's own (LegalClock.customLimit). */
    WORKS_PERIOD(12, Unit.MONTHS, Owner.APPLICANT, "DL 9/2022, art. 25.º"),
    /** Art. 30: works stopped for more than 30 days make the licence lapse. Runs beside the case clock. */
    WORKS_STOPPAGE(30, Unit.WORKING_DAYS, Owner.APPLICANT, "DL 9/2022, art. 30.º"),
    /** Q6, art. 16(1): last notice before archiving late technical designs; limit set by the legal settings. */
    DESIGNS_LAST_NOTICE(10, Unit.WORKING_DAYS, Owner.APPLICANT, "DL 9/2022, art. 16.º(1)"),
    FINAL_INSPECTION(30, Unit.WORKING_DAYS, Owner.ADMINISTRATION, "DL 9/2022, art. 38.º(7)"),
    USE_LICENCE(30, Unit.WORKING_DAYS, Owner.ADMINISTRATION, "DL 9/2022, art. 43.º"),
    EMBARGO_CONFIRMATION(7, Unit.WORKING_DAYS, Owner.ADMINISTRATION, "Lei 1/2025, art. 5.º(3)");

    public enum Unit { WORKING_DAYS, MONTHS }
    public enum Owner { ADMINISTRATION, APPLICANT, EXTERNAL_BODY }

    public final int limit;
    public final Unit unit;
    public final Owner owner;
    public final String article;

    ClockKind(int limit, Unit unit, Owner owner, String article) {
        this.limit = limit;
        this.unit = unit;
        this.owner = owner;
        this.article = article;
    }
}
