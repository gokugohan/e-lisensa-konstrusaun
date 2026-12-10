package tl.elisensa.applications;

import java.util.EnumSet;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import tl.elisensa.consultation.ConsultationService;

/**
 * Daily sweep of the deadlines that have no BPMN timer of their own (legal settings, ADR 0016):
 * Q3 (art. 15) overdue opinions, and Q12 AUTOMATIC (art. 30) licences with a lapse ground. Each case is handled in its
 * own transaction, so one failure does not stop the others. Logs counts and case ids only (no personal data).
 */
@Component
public class DeadlineSweep {

    private static final Logger log = LoggerFactory.getLogger(DeadlineSweep.class);

    private final ApplicationRepository applications;
    private final ConsultationService consultations;
    private final WorksService works;

    private final tl.elisensa.notifications.NotificationService notifications;

    public DeadlineSweep(ApplicationRepository applications, ConsultationService consultations, WorksService works,
                         tl.elisensa.notifications.NotificationService notifications) {
        this.notifications = notifications;
        this.applications = applications;
        this.consultations = consultations;
        this.works = works;
    }

    /** 06:00 in Dili, every day; deadlines count in whole working days, so once a day is enough. */
    @Scheduled(cron = "0 0 6 * * *", zone = "Asia/Dili")
    public void run() {
        int opinions = 0;
        int lapsed = 0;
        for (UUID id : consultations.casesWithOpenOpinions()) {
            try {
                consultations.sweep(id);
                opinions++;
            } catch (RuntimeException e) {
                log.warn("Opinion sweep failed for application {}: {}", id, e.getClass().getSimpleName());
            }
        }
        for (Application a : applications.findByStatusIn(EnumSet.of(ApplicationStatus.LICENCE_ISSUED, ApplicationStatus.WORKS))) {
            try {
                if (works.lapseAutomatically(a.getId())) lapsed++;
            } catch (RuntimeException e) {
                log.warn("Lapse sweep failed for application {}: {}", a.getId(), e.getClass().getSimpleName());
            }
        }
        int alerts = 0;
        try {
            alerts = notifications.sweepDeadlines(); // 75%, 90%, overdue (project rule 2)
        } catch (RuntimeException e) {
            log.warn("Deadline alerts failed: {}", e.getClass().getSimpleName());
        }
        log.info("Deadline sweep: {} cases with open opinions checked, {} licences lapsed automatically, {} alerts",
                opinions, lapsed, alerts);
    }
}
