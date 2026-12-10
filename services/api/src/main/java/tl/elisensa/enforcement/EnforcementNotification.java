package tl.elisensa.enforcement;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Who was told about the stop order and how (Law 1/2025 art. 4: in person to the technical director, licence holder,
 * foreman or workers; art. 5(6): the property owner is also notified). The name is personal data: staff only.
 */
@Entity
@Table(name = "enforcement_notification")
public class EnforcementNotification {

    public enum Party { TECHNICAL_DIRECTOR, LICENCE_HOLDER, FOREMAN, WORKER, OWNER }
    public enum How { IN_PERSON, POSTED_ON_SITE, REGISTERED_MAIL }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    private UUID caseId;
    @Enumerated(EnumType.STRING)
    private Party party;
    private String recipient;
    private LocalDate notifiedOn;
    @Enumerated(EnumType.STRING)
    private How how;
    private String recordedBy;

    protected EnforcementNotification() {}

    EnforcementNotification(UUID caseId, Party party, String recipient, LocalDate notifiedOn, How how, String recordedBy) {
        this.caseId = caseId;
        this.party = party;
        this.recipient = recipient;
        this.notifiedOn = notifiedOn;
        this.how = how;
        this.recordedBy = recordedBy;
    }

    public UUID getId() { return id; }
    public UUID getCaseId() { return caseId; }
    public Party getParty() { return party; }
    public String getRecipient() { return recipient; }
    public LocalDate getNotifiedOn() { return notifiedOn; }
    public How getHow() { return how; }
}
