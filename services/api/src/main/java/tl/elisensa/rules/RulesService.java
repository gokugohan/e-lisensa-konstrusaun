package tl.elisensa.rules;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.NoSuchElementException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tl.elisensa.security.Caller;
import tools.jackson.databind.json.JsonMapper;

/**
 * Legal settings (ADR 0016). Reading is open to every signed-in user (the rules are not secret); changing them is
 * reserved to the legal administrator, always with a reason, and makes a new version. Cases already submitted keep
 * their version (ApplicationService freezes it at submission).
 */
@Service
public class RulesService {

    public record Version(int version, RuleSet settings, String note, Instant changedAt, boolean byMe) {}

    private final RuleSetRepository versions;
    private final JsonMapper json;
    private final Clock clock;

    public RulesService(RuleSetRepository versions, JsonMapper json, Clock clock) {
        this.versions = versions;
        this.json = json;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public int currentVersion() {
        return versions.findFirstByOrderByVersionDesc().orElseThrow().getVersion();
    }

    @Transactional(readOnly = true)
    public RuleSet current() {
        return parse(versions.findFirstByOrderByVersionDesc().orElseThrow());
    }

    /** The settings of a version; {@code null} = the current ones (a draft, not yet submitted). */
    @Transactional(readOnly = true)
    public RuleSet at(Integer version) {
        if (version == null) return current();
        return parse(versions.findById(version).orElseThrow(() -> new NoSuchElementException("err.rules.noVersion")));
    }

    @Transactional(readOnly = true)
    public Version version(Integer version, Caller caller) {
        RuleSetVersion v = version == null ? versions.findFirstByOrderByVersionDesc().orElseThrow()
                : versions.findById(version).orElseThrow(() -> new NoSuchElementException("err.rules.noVersion"));
        return view(v, caller);
    }

    /** History, newest first. Who changed it is shown only as "you" or not: subjects stay out of the browser. */
    @Transactional(readOnly = true)
    public List<Version> history(Caller caller) {
        requireLegalAdmin(caller);
        return versions.findAllByOrderByVersionDesc().stream().map(v -> view(v, caller)).toList();
    }

    /** A new version of all settings, with the reason (e.g. MOP's answer and its date). */
    @Transactional
    public Version change(RuleSet next, String note, Caller caller) {
        requireLegalAdmin(caller);
        if (note == null || note.isBlank()) throw new IllegalArgumentException("err.reasonRequired");
        next.validate();
        if (next.equals(current())) throw new IllegalArgumentException("err.rules.unchanged");
        int number = currentVersion() + 1;
        RuleSetVersion v = versions.save(new RuleSetVersion(number, json.writeValueAsString(next), note.strip(),
                caller.subject(), Instant.now(clock)));
        return view(v, caller);
    }

    private Version view(RuleSetVersion v, Caller caller) {
        return new Version(v.getVersion(), parse(v), v.getNote(), v.getChangedAt(), caller.subject().equals(v.getChangedBy()));
    }

    private RuleSet parse(RuleSetVersion v) {
        return json.readValue(v.getSettings(), RuleSet.class);
    }

    private static void requireLegalAdmin(Caller caller) {
        if (!caller.legalAdmin()) throw new AccessDeniedException("err.forbidden");
    }
}
