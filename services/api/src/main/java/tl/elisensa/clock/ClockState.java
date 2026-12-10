package tl.elisensa.clock;

import java.time.LocalDate;

/** What a screen or an alert needs to know about a clock on a given day. */
public record ClockState(
        ClockKind kind,
        String article,
        ClockKind.Owner owner,
        int limit,
        ClockKind.Unit unit,
        int used,
        int left,
        LocalDate due,
        boolean paused,
        boolean overdue,
        double ratio) {}
