package tl.elisensa.calendar;

import java.time.LocalDate;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

/** Builds the working-day calendar from the holiday table. Reloaded on each call: the table is tiny. */
@Service
public class CalendarService {

    private final HolidayRepository holidays;

    public CalendarService(HolidayRepository holidays) {
        this.holidays = holidays;
    }

    public WorkingDayCalendar calendar() {
        return new WorkingDayCalendar(holidays.findAll().stream().map(Holiday::getDay).collect(Collectors.toSet()));
    }

    public LocalDate addWorkingDays(LocalDate start, int n) {
        return calendar().addWorkingDays(start, n);
    }
}
