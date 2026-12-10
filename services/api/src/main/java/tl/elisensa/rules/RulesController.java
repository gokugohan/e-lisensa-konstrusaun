package tl.elisensa.rules;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import tl.elisensa.rules.RulesService.Version;
import tl.elisensa.security.Caller;

/** Legal settings (ADR 0016): read by every signed-in user; changed only by the legal administrator. */
@RestController
public class RulesController {

    public record Change(@NotNull RuleSet settings, @NotBlank @Size(max = 2000) String note) {}

    private final RulesService rules;

    public RulesController(RulesService rules) {
        this.rules = rules;
    }

    @GetMapping("/api/rules")
    public Version current(Authentication auth) {
        return rules.version(null, Caller.from(auth));
    }

    @GetMapping("/api/rules/versions/{version}")
    public Version version(@PathVariable int version, Authentication auth) {
        return rules.version(version, Caller.from(auth));
    }

    @GetMapping("/api/admin/rules/history")
    public List<Version> history(Authentication auth) {
        return rules.history(Caller.from(auth));
    }

    @PostMapping("/api/admin/rules")
    public Version change(@Valid @RequestBody Change body, Authentication auth) {
        return rules.change(body.settings(), body.note(), Caller.from(auth));
    }
}
