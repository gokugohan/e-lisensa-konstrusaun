package tl.elisensa.calendar;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Set;

/**
 * Working-day arithmetic for legal deadlines.
 * DL 9/2022, art. 54: deadlines expressed in days are counted in working days.
 * Holidays come from the {@code holiday} table (configuration, maintained by admins).
 *
 * Pure and immutable so it can be unit-tested without Spring.
 */
public final class WorkingDayCalendar {

    private final Set<LocalDate> holidays;

    public WorkingDayCalendar(Set<LocalDate> holidays) {
        this.holidays = Set.copyOf(holidays);
    }

    public boolean isWorkingDay(LocalDate d) {
        DayOfWeek w = d.getDayOfWeek();
        return w != DayOfWeek.SATURDAY && w != DayOfWeek.SUNDAY && !holidays.contains(d);
    }

    /** The date that falls {@code n} working days after {@code start} (start itself not counted). */
    public LocalDate addWorkingDays(LocalDate start, int n) {
        if (n < 0) throw new IllegalArgumentException("n must be >= 0");
        LocalDate d = start;
        int left = n;
        while (left > 0) {
            d = d.plusDays(1);
            if (isWorkingDay(d)) left--;
        }
        return d;
    }

    /** Working days elapsed after {@code from} up to and including {@code to}; negative if reversed. */
    public int workingDaysBetween(LocalDate from, LocalDate to) {
        if (from.equals(to)) return 0;
        boolean forward = from.isBefore(to);
        LocalDate lo = forward ? from : to;
        LocalDate hi = forward ? to : from;
        int n = 0;
        for (LocalDate d = lo.plusDays(1); !d.isAfter(hi); d = d.plusDays(1)) {
            if (isWorkingDay(d)) n++;
        }
        return forward ? n : -n;
    }
}
