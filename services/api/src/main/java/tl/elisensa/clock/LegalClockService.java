package tl.elisensa.clock;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tl.elisensa.calendar.CalendarService;
import tl.elisensa.calendar.WorkingDayCalendar;

/**
 * Starts, pauses, resumes and evaluates legal clocks.
 * The case clock: only one runs at a time; starting a new one stops the previous one.
 * Consultation clocks (art. 15(3)) run beside it, one per consulted body, and never affect it.
 */
@Service
public class LegalClockService {

    private final LegalClockRepository clocks;
    private final CalendarService calendars;
    private final Clock clock;

    public LegalClockService(LegalClockRepository clocks, CalendarService calendars, Clock clock) {
        this.clocks = clocks;
        this.calendars = calendars;
        this.clock = clock;
    }

    public LocalDate today() {
        return LocalDate.now(clock);
    }

    @Transactional
    public LegalClock start(UUID applicationId, ClockKind kind, LocalDate startedOn) {
        current(applicationId).ifPresent(c -> c.stop(today()));
        return clocks.save(new LegalClock(applicationId, kind, startedOn));
    }

    /** Starts a case clock whose limit is set for this case (art. 25: the works period in the licence). */
    @Transactional
    public LegalClock start(UUID applicationId, ClockKind kind, LocalDate startedOn, int limit) {
        LegalClock c = start(applicationId, kind, startedOn);
        c.limitTo(limit);
        return c;
    }

    /** A clock beside the case clock, named by {@code subject} (e.g. "STOPPAGE", art. 30). */
    @Transactional
    public LegalClock startSide(UUID applicationId, ClockKind kind, String subject, LocalDate startedOn) {
        return clocks.save(new LegalClock(applicationId, kind, subject, startedOn));
    }

    @Transactional
    public void stopSide(UUID applicationId, String subject) {
        stopConsultation(applicationId, subject);
    }

    public Optional<ClockState> sideState(UUID applicationId, String subject) {
        return consultationState(applicationId, subject);
    }

    @Transactional
    public void pause(UUID applicationId) {
        current(applicationId).ifPresent(c -> c.pause(today()));
    }

    @Transactional
    public void resume(UUID applicationId) {
        current(applicationId).ifPresent(c -> {
            if (c.isPaused()) {
                int paused = calendars.calendar().workingDaysBetween(c.getPausedOn(), today());
                c.resume(Math.max(0, paused));
            }
        });
    }

    @Transactional
    public void stop(UUID applicationId) {
        current(applicationId).ifPresent(c -> c.stop(today()));
    }

    /** Lengthens the running case clock, which must be of the given kind (e.g. art. 16(1) extension). */
    @Transactional
    public void extendCurrent(UUID applicationId, ClockKind kind, int units) {
        LegalClock c = current(applicationId)
                .filter(x -> x.getKind() == kind)
                .orElseThrow(() -> new IllegalStateException("err.noTechDesignsPeriod"));
        c.extend(units);
    }

    /** Starts the 30-working-day opinion clock of one body (art. 15(3)). */
    @Transactional
    public LegalClock startConsultation(UUID applicationId, String body, LocalDate sentOn) {
        return clocks.save(new LegalClock(applicationId, ClockKind.EXTERNAL_OPINION, body, sentOn));
    }

    @Transactional
    public void stopConsultation(UUID applicationId, String body) {
        clocks.findFirstByApplicationIdAndSubjectAndStoppedOnIsNull(applicationId, body)
                .ifPresent(c -> c.stop(today()));
    }

    public Optional<ClockState> consultationState(UUID applicationId, String body) {
        return clocks.findFirstByApplicationIdAndSubjectAndStoppedOnIsNull(applicationId, body)
                .map(c -> evaluate(c, today(), calendars.calendar()));
    }

    /** Ends every running clock of the case, including open consultations (the decision has been taken). */
    @Transactional
    public void stopAll(UUID applicationId) {
        clocks.findByApplicationIdAndStoppedOnIsNull(applicationId).forEach(c -> c.stop(today()));
    }

    public Optional<LegalClock> current(UUID applicationId) {
        return clocks.findFirstByApplicationIdAndSubjectIsNullAndStoppedOnIsNullOrderByStartedOnDesc(applicationId);
    }

    public Optional<ClockState> currentState(UUID applicationId) {
        return current(applicationId).map(c -> evaluate(c, today(), calendars.calendar()));
    }

    /** Pure evaluation, reused by tests and the morning alert sweep. */
    public static ClockState evaluate(LegalClock c, LocalDate today, WorkingDayCalendar cal) {
        ClockKind k = c.getKind();
        int limit = c.limit();
        if (k.unit == ClockKind.Unit.MONTHS) {
            LocalDate due = c.getStartedOn().plusMonths(limit);
            int total = Math.max(1, cal.workingDaysBetween(c.getStartedOn(), due));
            int used = Math.max(0, cal.workingDaysBetween(c.getStartedOn(), today));
            int left = cal.workingDaysBetween(today, due);
            return new ClockState(k, k.article, k.owner, limit, k.unit, used, left, due, false, left < 0,
                    Math.min(1.0, (double) used / total));
        }
        LocalDate end = c.isPaused() ? c.getPausedOn() : today;
        int used = Math.max(0, cal.workingDaysBetween(c.getStartedOn(), end) - c.getPausedWorkingDays());
        int left = limit - used;
        LocalDate due = cal.addWorkingDays(end, Math.max(0, left));
        return new ClockState(k, k.article, k.owner, limit, k.unit, used, left, due, c.isPaused(), left < 0,
                Math.min(1.0, (double) used / limit));
    }

    /** A running clock with its state today: the case clock (subject null) or a side clock (a body, "STOPPAGE"). */
    public record RunningClock(UUID clockId, UUID applicationId, String subject, ClockState state) {}

    /** Every running clock, for the deadline alerts (75%, 90%, overdue). */
    @Transactional(readOnly = true)
    public java.util.List<RunningClock> running() {
        LocalDate today = today();
        WorkingDayCalendar cal = calendars.calendar();
        return clocks.findByStoppedOnIsNull().stream()
                .map(c -> new RunningClock(c.getId(), c.getApplicationId(), c.getSubject(), evaluate(c, today, cal)))
                .toList();
    }

    /** Due date for a BPMN timer, as an ISO date-time at 08:00 local time. */
    public String dueIso(UUID applicationId) {
        return currentState(applicationId)
                .map(s -> s.due().atTime(8, 0).toString())
                .orElseThrow(() -> new IllegalStateException("No running clock for " + applicationId));
    }
}
