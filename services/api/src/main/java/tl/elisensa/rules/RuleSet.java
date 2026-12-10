package tl.elisensa.rules;

import java.util.List;
import java.util.Set;

/**
 * The legal settings: how the system reads the points of DL 9/2022 that MOP has not yet settled (question numbers
 * refer to the "Questões jurídicas para o MOP" document). Only options that the system actually implements are here;
 * each field names its article. A case keeps the version in force at submission.
 */
public record RuleSet(
        /** Q2, art. 15(3): bodies MOP may consult (each needs a login role "body-..."). */
        List<String> consultedBodies,
        /** Q4, arts. 13(4), 15: whether opinions limit the preliminary decision. */
        OpinionsRule opinionsBeforeDecision,
        /** Q4: bodies whose unfavourable opinion binds MOP (used with UNFAVOURABLE_BINDS). */
        List<String> bindingBodies,
        /** Q5, art. 16(1): who grants the one extension of the technical-designs period, and its maximum. */
        Decider extensionGrantedBy,
        int extensionMaxMonths,
        /** Q7, art. 22(6): where the 120 working days for the licence decision start. */
        ClockStart licenceClockFrom,
        /** Q10, art. 27: how the holder appears on the site notice (the public check always shows initials). */
        HolderOnNotice siteNoticeHolder,
        /** Q11, art. 25: works period proposed to the applicant, and the maximum allowed (months). */
        int defaultWorksMonths,
        int maxWorksMonths,
        /** Q12, art. 30: who declares the licence lapsed (late start, long stop). */
        Decider lapseDeclaredBy,
        /** Q13, arts. 38-39: standard inspection committee, offered when scheduling (may be changed per case). */
        String inspectionCommittee,
        /** Q1, art. 11: a simplified-regime case goes from the completeness check straight to the licence decision. */
        boolean simplifiedSkipsPrelim,
        /** Q3, art. 15: what a body's silence after 30 working days means. */
        OpinionSilence opinionSilence,
        /** Q6, art. 16(1): what happens when the technical designs are late. */
        LateDesigns lateDesigns,
        /** Q6: working days of the last notice before archiving (used with ARCHIVE). */
        int archiveNoticeDays,
        /** Q15, art. 30: who grants the one extension of the works period (at most half of it). */
        Decider worksExtensionGrantedBy,
        /** Q17, Law 1/2025 art. 7: who decides the measure (legalise / correct / demolish) after a confirmed stop order. */
        EnforcementDecider enforcementDecidedBy,
        /** Q16, Law 1/2025: whether its day counts (7, 10, 20, 30) are working days (the law says "dias"). */
        boolean enforcementWorkingDays) {

    public enum OpinionsRule { NONE_BLOCK, ALL_REQUIRED, UNFAVOURABLE_BINDS }
    /** AUTOMATIC: no person decides (only for the lapse, question 12). */
    public enum Decider { TECHNICIAN, DIRECTOR, AUTOMATIC }
    /** FLAG: only marked overdue. FAVOURABLE: recorded as a tacit favourable opinion. WAIT: MOP waits, its clock paused. */
    public enum OpinionSilence { FLAG, FAVOURABLE, WAIT }
    /** FLAG: only marked overdue. LAPSE: the application lapses. ARCHIVE: last notice, then archived. */
    public enum LateDesigns { FLAG, LAPSE, ARCHIVE }
    public enum ClockStart { TECHNICAL_DESIGNS, APPLICATION }
    public enum EnforcementDecider { HEAD_OF_SERVICE, DIRECTOR }
    public enum HolderOnNotice { INITIALS, FULL_NAME }

    /** Mirrors tl.elisensa.consultation.ConsultationBody (a test keeps them equal; rules may not depend on it). */
    public static final Set<String> KNOWN_BODIES = Set.of("ANLA", "FIRE", "EDTL", "BTL", "CIVIL_PROTECTION");

    /** Checks a proposed version; error keys are translated by the web app. */
    public void validate() {
        if (consultedBodies == null || opinionsBeforeDecision == null || bindingBodies == null || extensionGrantedBy == null
                || licenceClockFrom == null || siteNoticeHolder == null || lapseDeclaredBy == null || opinionSilence == null
                || lateDesigns == null || worksExtensionGrantedBy == null || enforcementDecidedBy == null) {
            throw new IllegalArgumentException("err.rules.missing");
        }
        if (extensionGrantedBy == Decider.AUTOMATIC || worksExtensionGrantedBy == Decider.AUTOMATIC) {
            throw new IllegalArgumentException("err.rules.extensionAutomatic");
        }
        if (archiveNoticeDays < 1 || archiveNoticeDays > 60) throw new IllegalArgumentException("err.rules.archiveNotice");
        if (!KNOWN_BODIES.containsAll(consultedBodies) || !consultedBodies.containsAll(bindingBodies)) {
            throw new IllegalArgumentException("err.rules.unknownBody");
        }
        if (opinionsBeforeDecision == OpinionsRule.UNFAVOURABLE_BINDS && bindingBodies.isEmpty()) {
            throw new IllegalArgumentException("err.rules.noBindingBodies");
        }
        if (extensionMaxMonths < 1 || extensionMaxMonths > 24) throw new IllegalArgumentException("err.rules.extensionMax");
        if (maxWorksMonths < 1 || maxWorksMonths > 120 || defaultWorksMonths < 1 || defaultWorksMonths > maxWorksMonths) {
            throw new IllegalArgumentException("err.rules.worksMonths");
        }
        if (inspectionCommittee != null && inspectionCommittee.length() > 500) {
            throw new IllegalArgumentException("err.rules.committee");
        }
    }
}
