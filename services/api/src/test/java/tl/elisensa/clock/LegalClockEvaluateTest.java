package tl.elisensa.clock;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tl.elisensa.calendar.WorkingDayCalendar;

class LegalClockEvaluateTest {

    private final WorkingDayCalendar cal = new WorkingDayCalendar(Set.of());
    private final LocalDate mon = LocalDate.parse("2026-11-02");

    @Test
    void art13_2_completenessClockCountsDown() {
        LegalClock c = new LegalClock(UUID.randomUUID(), ClockKind.COMPLETENESS_CHECK, mon);
        ClockState s = LegalClockService.evaluate(c, mon.plusDays(14), cal); // two full weeks = 10 working days
        assertThat(s.used()).isEqualTo(10);
        assertThat(s.left()).isEqualTo(20);
        assertThat(s.overdue()).isFalse();
        assertThat(s.article()).isEqualTo("DL 9/2022, art. 13.º(2)");
    }

    @Test
    void art13_3_correctionRequestPausesClock() {
        LegalClock c = new LegalClock(UUID.randomUUID(), ClockKind.COMPLETENESS_CHECK, mon);
        c.pause(mon.plusDays(14));                                     // paused after 10 working days
        ClockState later = LegalClockService.evaluate(c, mon.plusDays(42), cal); // four weeks later
        assertThat(later.paused()).isTrue();
        assertThat(later.used()).isEqualTo(10);

        c.resume(cal.workingDaysBetween(mon.plusDays(14), mon.plusDays(42))); // 20 working days paused
        ClockState resumed = LegalClockService.evaluate(c, mon.plusDays(42), cal);
        assertThat(resumed.paused()).isFalse();
        assertThat(resumed.used()).isEqualTo(10);
        assertThat(resumed.left()).isEqualTo(20);
    }

    @Test
    void art22_6_licenceDecisionOverdueAfter120WorkingDays() {
        LegalClock c = new LegalClock(UUID.randomUUID(), ClockKind.LICENCE_DECISION, mon);
        ClockState s = LegalClockService.evaluate(c, cal.addWorkingDays(mon, 121), cal);
        assertThat(s.overdue()).isTrue();
        assertThat(s.left()).isEqualTo(-1);
    }

    @Test
    void art16_1_technicalDesignsDueInSixCalendarMonths() {
        LegalClock c = new LegalClock(UUID.randomUUID(), ClockKind.TECHNICAL_DESIGNS, mon);
        assertThat(LegalClockService.evaluate(c, mon, cal).due()).isEqualTo("2027-05-02");
    }
}
