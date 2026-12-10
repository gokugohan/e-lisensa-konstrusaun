package tl.elisensa.calendar;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;

/** A public holiday in Timor-Leste. Maintained as configuration; movable dates must be confirmed each year. */
@Entity
@Table(name = "holiday")
public class Holiday {

    @Id
    private LocalDate day;

    private String name;

    /** True when the date is an estimate (e.g. Eid) awaiting the official government announcement. */
    private boolean estimated;

    protected Holiday() {}

    public Holiday(LocalDate day, String name, boolean estimated) {
        this.day = day;
        this.name = name;
        this.estimated = estimated;
    }

    /** The government announced the date (it was an estimate). */
    public void confirm() { this.estimated = false; }

    public LocalDate getDay() { return day; }
    public String getName() { return name; }
    public boolean isEstimated() { return estimated; }
}
