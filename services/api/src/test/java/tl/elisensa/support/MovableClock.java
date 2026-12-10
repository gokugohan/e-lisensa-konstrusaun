package tl.elisensa.support;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;

/** A clock tests can move forward. Starts Mon 2 Nov 2026, 09:00 Dili (a holiday: Finados). */
public final class MovableClock extends Clock {
    private Instant now = Instant.parse("2026-11-02T00:00:00Z");
    private final ZoneId zone = ZoneId.of("Asia/Dili");

    public void advance(Duration d) { now = now.plus(d); }

    /** Jumps to 09:00 Dili of the given day (ISO date), e.g. "2026-11-03". */
    public void setDate(String isoDate) { now = Instant.parse(isoDate + "T00:00:00Z"); }

    @Override public ZoneId getZone() { return zone; }
    @Override public Clock withZone(ZoneId z) { return this; }
    @Override public Instant instant() { return now; }
}
