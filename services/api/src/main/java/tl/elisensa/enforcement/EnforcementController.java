package tl.elisensa.enforcement;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import tl.elisensa.enforcement.EnforcementCase.Measure;
import tl.elisensa.enforcement.EnforcementService.CaseView;
import tl.elisensa.enforcement.EnforcementService.PublicView;
import tl.elisensa.security.Caller;

/** Enforcement (Law 1/2025) and fines (DL 9/2022 art. 46). Staff endpoints; the public status needs no login. */
@RestController
public class EnforcementController {

    public record Open(@NotBlank @Pattern(regexp = "[A-Za-z]{3}-[A-Za-z]{3}-\\d{5}") String parcelCadastralId,
                       @NotBlank @Size(max = 300) String location, @NotNull Offence finding,
                       @NotBlank @Size(max = 2000) String description, @Size(max = 20) String licenceReference) {}
    public record Decide(@NotNull Measure measure, @NotBlank @Size(max = 2000) String note, @NotNull LocalDate deadline) {}
    public record Link(@NotBlank @Size(max = 20) String applicationReference) {}
    public record Close(@NotBlank @Size(max = 2000) String note) {}
    public record NotConfirm(@NotBlank @Size(max = 2000) String note) {}
    public record OrderMeasure(@NotNull EnforcementMeasure.Kind kind, @NotBlank @Size(max = 2000) String reasons,
                               java.util.Set<String> options, LocalDate until) {}
    public record Costs(@NotNull @DecimalMin("1") BigDecimal amountUsd) {}
    public record IssueFine(@NotNull Offence offence, boolean company, @NotNull @DecimalMin("1") BigDecimal amountUsd,
                            @NotBlank @Size(max = 200) String offenderName, @NotBlank @Size(max = 2000) String reasons) {}

    public record Report(@NotNull java.time.Instant foundAt, @Size(max = 1000) String witnesses, @NotBlank @Size(max = 2000) String worksState) {}
    public record Notify(@NotNull EnforcementNotification.Party party, @NotBlank @Size(max = 200) String recipient,
                         @NotNull LocalDate notifiedOn, @NotNull EnforcementNotification.How how) {}
    public record Appeal(@NotNull EnforcementAppeal.Kind kind, @NotBlank @Size(max = 200) String against, @NotNull LocalDate filedOn,
                         @Size(max = 2000) String note) {}
    public record AppealOutcome(@NotNull EnforcementAppeal.Outcome outcome, @NotBlank @Size(max = 2000) String note) {}

    private final EnforcementService service;
    private final StopOrderNotice notice;

    public EnforcementController(EnforcementService service, StopOrderNotice notice) {
        this.service = service;
        this.notice = notice;
    }

    @GetMapping("/api/enforcement")
    public List<CaseView> list(Authentication auth) { return service.list(Caller.from(auth)); }

    @PostMapping("/api/enforcement")
    public CaseView open(@Valid @RequestBody Open b, Authentication auth) {
        return service.open(b.parcelCadastralId(), b.location(), b.finding(), b.description(), b.licenceReference(), Caller.from(auth));
    }

    @GetMapping("/api/enforcement/{id}")
    public CaseView get(@PathVariable UUID id, Authentication auth) { return service.find(id, Caller.from(auth)); }

    @PostMapping("/api/enforcement/{id}/confirm")
    public CaseView confirm(@PathVariable UUID id, Authentication auth) { return service.confirm(id, Caller.from(auth)); }

    @PostMapping("/api/enforcement/{id}/not-confirm")
    public CaseView notConfirm(@PathVariable UUID id, @Valid @RequestBody NotConfirm b, Authentication auth) {
        return service.notConfirm(id, b.note(), Caller.from(auth));
    }

    @PostMapping("/api/enforcement/{id}/measures")
    public CaseView measure(@PathVariable UUID id, @Valid @RequestBody OrderMeasure b, Authentication auth) {
        return service.orderMeasure(id, b.kind(), b.reasons(), b.options(), b.until(), Caller.from(auth));
    }

    @PostMapping("/api/enforcement/measures/{measureId}/costs")
    public CaseView costs(@PathVariable UUID measureId, @Valid @RequestBody Costs b, Authentication auth) {
        return service.demolitionCosts(measureId, b.amountUsd(), Caller.from(auth));
    }

    @PostMapping("/api/enforcement/{id}/disobedience")
    public CaseView disobedience(@PathVariable UUID id, @Valid @RequestBody Close b, Authentication auth) {
        return service.disobedience(id, b.note(), Caller.from(auth));
    }

    @PostMapping("/api/enforcement/{id}/decision")
    public CaseView decide(@PathVariable UUID id, @Valid @RequestBody Decide b, Authentication auth) {
        return service.decide(id, b.measure(), b.note(), b.deadline(), Caller.from(auth));
    }

    @PostMapping("/api/enforcement/{id}/legalisation")
    public CaseView link(@PathVariable UUID id, @Valid @RequestBody Link b, Authentication auth) {
        return service.linkLegalisation(id, b.applicationReference(), Caller.from(auth));
    }

    @PostMapping("/api/enforcement/{id}/close")
    public CaseView close(@PathVariable UUID id, @Valid @RequestBody Close b, Authentication auth) {
        return service.close(id, b.note(), Caller.from(auth));
    }

    @PostMapping("/api/enforcement/{id}/report")
    public CaseView report(@PathVariable UUID id, @Valid @RequestBody Report b, Authentication auth) {
        return service.recordReport(id, b.foundAt(), b.witnesses(), b.worksState(), Caller.from(auth));
    }

    @PostMapping("/api/enforcement/{id}/notifications")
    public CaseView notifyParty(@PathVariable UUID id, @Valid @RequestBody Notify b, Authentication auth) {
        return service.notifyParty(id, b.party(), b.recipient(), b.notifiedOn(), b.how(), Caller.from(auth));
    }

    @PostMapping("/api/enforcement/{id}/appeals")
    public CaseView appeal(@PathVariable UUID id, @Valid @RequestBody Appeal b, Authentication auth) {
        return service.fileAppeal(id, b.kind(), b.against(), b.filedOn(), b.note(), Caller.from(auth));
    }

    @PostMapping("/api/enforcement/appeals/{appealId}/outcome")
    public CaseView appealOutcome(@PathVariable UUID appealId, @Valid @RequestBody AppealOutcome b, Authentication auth) {
        return service.decideAppeal(appealId, b.outcome(), b.note(), Caller.from(auth));
    }

    @PostMapping("/api/enforcement/{id}/fines")
    public CaseView fine(@PathVariable UUID id, @Valid @RequestBody IssueFine b, Authentication auth) {
        return service.fine(id, b.offence(), b.company(), b.amountUsd(), b.offenderName(), b.reasons(), Caller.from(auth));
    }

    @PostMapping("/api/enforcement/fines/{fineId}/paid")
    public CaseView finePaid(@PathVariable UUID fineId, Authentication auth) { return service.finePaid(fineId, Caller.from(auth)); }

    @PostMapping("/api/enforcement/fines/{fineId}/contested")
    public CaseView fineContested(@PathVariable UUID fineId, Authentication auth) {
        return service.fineContested(fineId, Caller.from(auth));
    }

    @GetMapping("/api/enforcement/{id}/notice.pdf")
    public ResponseEntity<byte[]> notice(@PathVariable UUID id, Authentication auth) {
        StopOrderNotice.Pdf p = notice.render(id, Caller.from(auth));
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline().filename(p.fileName(), StandardCharsets.UTF_8).build().toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(p.content());
    }

    @GetMapping("/api/enforcement/fines/{fineId}/notice.pdf")
    public ResponseEntity<byte[]> fineNotice(@PathVariable UUID fineId, Authentication auth) {
        StopOrderNotice.Pdf p = notice.fineNotice(fineId, Caller.from(auth));
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline().filename(p.fileName(), StandardCharsets.UTF_8).build().toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(p.content());
    }

    /** Public: anyone with the reference or the QR code sees the order's status, no names. */
    @GetMapping("/api/public/stop-orders/{reference}")
    public PublicView publicStatus(@PathVariable String reference) { return service.publicView(reference); }
}
