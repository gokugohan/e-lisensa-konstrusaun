package tl.elisensa.calendar;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** DL 9/2022, art. 54: deadlines count working days only. */
class WorkingDayCalendarTest {

    // 2026-11-28 (Sat) Proclamation; 2026-12-07 (Mon) Memory Day; 2026-12-08 (Tue) Immaculate Conception.
    private final WorkingDayCalendar cal = new WorkingDayCalendar(Set.of(
            LocalDate.parse("2026-11-28"), LocalDate.parse("2026-12-07"), LocalDate.parse("2026-12-08")));

    @Test
    void art54_weekendsAreNotCounted() {
        // Fri 20 Nov + 1 working day = Mon 23 Nov
        assertThat(cal.addWorkingDays(LocalDate.parse("2026-11-20"), 1)).isEqualTo("2026-11-23");
    }

    @Test
    void art54_holidaysAreSkipped() {
        // Fri 4 Dec + 1 working day: Mon 7 and Tue 8 are holidays → Wed 9 Dec
        assertThat(cal.addWorkingDays(LocalDate.parse("2026-12-04"), 1)).isEqualTo("2026-12-09");
    }

    @Test
    void art13_2_thirtyWorkingDaysFromWednesday18Nov2026() {
        // 30 working days from 18 Nov 2026, skipping weekends and the 7–8 Dec holidays.
        LocalDate due = cal.addWorkingDays(LocalDate.parse("2026-11-18"), 30);
        assertThat(cal.workingDaysBetween(LocalDate.parse("2026-11-18"), due)).isEqualTo(30);
        assertThat(cal.isWorkingDay(due)).isTrue();
    }

    @Test
    void workingDaysBetween_isInverseOfAdd() {
        LocalDate start = LocalDate.parse("2026-11-02");
        for (int n = 0; n <= 60; n++) {
            assertThat(cal.workingDaysBetween(start, cal.addWorkingDays(start, n))).isEqualTo(n);
        }
    }

    @Test
    void workingDaysBetween_isNegativeWhenReversed() {
        assertThat(cal.workingDaysBetween(LocalDate.parse("2026-11-23"), LocalDate.parse("2026-11-20"))).isEqualTo(-1);
    }
}
