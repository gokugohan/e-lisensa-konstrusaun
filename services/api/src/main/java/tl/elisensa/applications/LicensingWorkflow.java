package tl.elisensa.applications;

import java.util.UUID;
import org.flowable.engine.delegate.DelegateExecution;
import org.springframework.stereotype.Component;
import tl.elisensa.clock.LegalClockService;

/**
 * Callbacks used by processes/licensing.bpmn20.xml as ${licensing.xxx(execution)}.
 * Kept thin: each one turns a BPMN step into an {@link ApplicationService} state change.
 */
@Component("licensing")
public class LicensingWorkflow {

    private final ApplicationService applications;
    private final LegalClockService clocks;

    public LicensingWorkflow(ApplicationService applications, LegalClockService clocks) {
        this.applications = applications;
        this.clocks = clocks;
    }

    public void onSubmitted(DelegateExecution x) { applications.onSubmitted(id(x)); }

    public void onCorrectionsRequested(DelegateExecution x) {
        applications.onCorrectionsRequested(id(x), (String) x.getVariable("officerNote"));
    }

    public void onCorrectionsSubmitted(DelegateExecution x) { applications.onCorrectionsSubmitted(id(x)); }

    public void onComplete(DelegateExecution x) {
        applications.onComplete(id(x), (String) x.getVariable("officerNote"));
    }

    public void onPrelimApproved(DelegateExecution x) {
        applications.onPrelimApproved(id(x), (String) x.getVariable("officerNote"));
    }

    public void onPrelimRefused(DelegateExecution x) {
        applications.onPrelimRefused(id(x), (String) x.getVariable("officerNote"));
    }

    public void onTechSubmitted(DelegateExecution x) { applications.onTechSubmitted(id(x)); }

    public void onLicenceApproved(DelegateExecution x) {
        applications.onLicenceApproved(id(x), (String) x.getVariable("officerNote"));
    }

    public void onLicenceRefused(DelegateExecution x) {
        applications.onLicenceRefused(id(x), (String) x.getVariable("officerNote"));
    }

    public void onPaymentConfirmed(DelegateExecution x) { applications.onPaymentConfirmed(id(x)); }

    public void onLicenceIssued(DelegateExecution x) { applications.onLicenceIssued(id(x)); }

    public void onWorksStarted(DelegateExecution x) { applications.onWorksStarted(id(x)); }

    public void onInspectionRequested(DelegateExecution x) { applications.onInspectionRequested(id(x)); }

    public void onInspectionCorrections(DelegateExecution x) {
        applications.onInspectionCorrections(id(x), (String) x.getVariable("officerNote"));
    }

    public void onInspectionApproved(DelegateExecution x) {
        applications.onInspectionApproved(id(x), (String) x.getVariable("officerNote"));
    }

    public void onUseLicenceIssued(DelegateExecution x) { applications.onUseLicenceIssued(id(x)); }

    public void onLapseDeclared(DelegateExecution x) {
        Object actor = x.getVariable("lapseActor");
        applications.onLapseDeclared(id(x), (String) x.getVariable("officerNote"), actor == null ? "officer" : (String) actor);
    }

    public void onCompleteDirect(DelegateExecution x) {
        applications.onCompleteDirect(id(x), (String) x.getVariable("officerNote"));
    }

    public void onDesignsLapsed(DelegateExecution x) { applications.onDesignsLapsed(id(x)); }

    public void onArchiveNotice(DelegateExecution x) { applications.onArchiveNotice(id(x)); }

    public void onArchived(DelegateExecution x) { applications.onArchived(id(x)); }

    /** Q6, art. 16(1): FLAG, LAPSE or ARCHIVE, from the case's frozen legal settings. */
    public String lateDesignsRule(DelegateExecution x) {
        return applications.rulesOf(applications.byId(id(x))).lateDesigns().name();
    }

    public void onLapsed(DelegateExecution x) { applications.onLapsed(id(x)); }

    public void onTacitRefusal(DelegateExecution x) { applications.onTacitRefusal(id(x)); }

    public void onOverdue(DelegateExecution x) { applications.onOverdue(id(x)); }

    /** ISO date-time for a timer: the due date of the running legal clock (working days, holidays excluded). */
    public String clockDue(DelegateExecution x) { return clocks.dueIso(id(x)); }

    private static UUID id(DelegateExecution x) {
        return UUID.fromString((String) x.getVariable("applicationId"));
    }
}
