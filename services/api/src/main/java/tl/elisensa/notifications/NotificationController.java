package tl.elisensa.notifications;

import java.util.List;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import tl.elisensa.notifications.NotificationService.NotificationView;
import tl.elisensa.security.Caller;

/** The signed-in user's notices (own + their roles' shared inboxes). Polled by the web app every 60 s (ADR 0005). */
@RestController
public class NotificationController {

    private final NotificationService service;

    public NotificationController(NotificationService service) {
        this.service = service;
    }

    @GetMapping("/api/notifications")
    public List<NotificationView> inbox(Authentication auth) {
        return service.inbox(Caller.from(auth));
    }

    @PostMapping("/api/notifications/{id}/read")
    public NotificationView read(@PathVariable UUID id, Authentication auth) {
        return service.markRead(id, Caller.from(auth));
    }
}
