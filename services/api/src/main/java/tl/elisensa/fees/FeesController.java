package tl.elisensa.fees;

import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import tl.elisensa.fees.FeeService.FeeNoticeView;
import tl.elisensa.security.Caller;

/** Fees and payment (DL 9/2022 arts. 21(3), 24). Roles by path in SecurityConfig; rules in {@link FeeService}. */
@RestController
public class FeesController {

    public record PaymentDecision(boolean confirm, String note) {}

    private final FeeService service;

    public FeesController(FeeService service) {
        this.service = service;
    }

    @GetMapping("/api/applications/{id}/fees")
    public FeeNoticeView notice(@PathVariable UUID id, Authentication auth) {
        return service.notice(id, Caller.from(auth));
    }

    @PostMapping("/api/applications/{id}/fees/declare")
    public FeeNoticeView declare(@PathVariable UUID id, Authentication auth) {
        return service.declarePaid(id, Caller.from(auth));
    }

    @PostMapping("/api/officer/applications/{id}/payment")
    public FeeNoticeView decide(@PathVariable UUID id, @RequestBody PaymentDecision body, Authentication auth) {
        return service.decidePayment(id, body.confirm(), body.note(), Caller.from(auth));
    }
}
