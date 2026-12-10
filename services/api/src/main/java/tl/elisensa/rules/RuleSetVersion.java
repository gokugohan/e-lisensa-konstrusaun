package tl.elisensa.rules;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** One numbered version of all legal settings. Never updated: a change is a new version. */
@Entity
@Table(name = "rule_set")
public class RuleSetVersion {

    @Id
    private int version;
    private String settings;
    private String note;
    private String changedBy;
    private Instant changedAt;

    protected RuleSetVersion() {}

    RuleSetVersion(int version, String settings, String note, String changedBy, Instant changedAt) {
        this.version = version;
        this.settings = settings;
        this.note = note;
        this.changedBy = changedBy;
        this.changedAt = changedAt;
    }

    public int getVersion() { return version; }
    String getSettings() { return settings; }
    public String getNote() { return note; }
    public String getChangedBy() { return changedBy; }
    public Instant getChangedAt() { return changedAt; }
}
