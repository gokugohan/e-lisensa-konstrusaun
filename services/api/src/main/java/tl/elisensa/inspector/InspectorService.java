package tl.elisensa.inspector;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tl.elisensa.applications.Application;
import tl.elisensa.applications.ApplicationRepository;
import tl.elisensa.applications.ApplicationStatus;
import tl.elisensa.applications.InspectionRepository;
import tl.elisensa.audit.AuditService;
import tl.elisensa.documents.DocumentStore;
import tl.elisensa.documents.FileProperties;
import tl.elisensa.documents.FileType;
import tl.elisensa.documents.VirusScanner;
import tl.elisensa.enforcement.EnforcementCase;
import tl.elisensa.enforcement.EnforcementCaseRepository;
import tl.elisensa.enforcement.EnforcementService;
import tl.elisensa.enforcement.Offence;
import tl.elisensa.security.Caller;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * The inspector app's server side (owner's choices, 19 Nov 2026). Visits and photos come from the phone, possibly
 * hours after they were recorded offline; ids are the phone's, so a repeated sync stores nothing twice. A visit to an
 * unlicensed site can start a stop order (Law 1/2025 art. 4). Photos are virus-checked, must be JPEG or PNG, and are
 * re-encoded so their EXIF metadata (device, sometimes location) is dropped; the location is kept as the app recorded it.
 */
@Service
public class InspectorService {

    public enum ItemKind { INSPECTION, WORKS, ENFORCEMENT }

    /** What the inspector needs on site: no names (rule 6). */
    public record AgendaItem(ItemKind kind, UUID applicationId, UUID enforcementCaseId, String reference,
                             String parcelCadastralId, String what, LocalDate date) {}
    public record StopOrderRequest(String location, Offence finding, String description) {}
    public record VisitRequest(UUID applicationId, UUID enforcementCaseId, String parcelCadastralId, Instant visitedAt,
                               BigDecimal latitude, BigDecimal longitude, Integer accuracyM, Map<String, String> checklist,
                               String notes, StopOrderRequest stopOrder) {}
    public record PhotoView(UUID id, Instant takenAt, BigDecimal latitude, BigDecimal longitude) {}
    public record VisitView(UUID id, UUID applicationId, UUID enforcementCaseId, String enforcementReference,
                            String parcelCadastralId, Instant visitedAt, Instant receivedAt, BigDecimal latitude,
                            BigDecimal longitude, Integer accuracyM, Map<String, String> checklist, String notes,
                            boolean mine, List<PhotoView> photos) {}
    public record Photo(String contentType, byte[] content) {}

    static final Set<String> RESULTS = Set.of("OK", "NOT_OK", "NA");

    private final SiteVisitRepository visits;
    private final VisitPhotoRepository photos;
    private final ApplicationRepository applications;
    private final InspectionRepository inspections;
    private final EnforcementCaseRepository enforcementCases;
    private final EnforcementService enforcement;
    private final AuditService audit;
    private final DocumentStore store;
    private final VirusScanner scanner;
    private final FileProperties files;
    private final JsonMapper json;
    private final Clock clock;
    private final List<String> checklistItems;

    public InspectorService(SiteVisitRepository visits, VisitPhotoRepository photos, ApplicationRepository applications,
                            InspectionRepository inspections, EnforcementCaseRepository enforcementCases,
                            EnforcementService enforcement, AuditService audit, DocumentStore store, VirusScanner scanner,
                            FileProperties files, JsonMapper json, Clock clock,
                            @Value("${elisensa.inspector.checklist}") List<String> checklistItems) {
        this.visits = visits;
        this.photos = photos;
        this.applications = applications;
        this.inspections = inspections;
        this.enforcementCases = enforcementCases;
        this.enforcement = enforcement;
        this.audit = audit;
        this.store = store;
        this.scanner = scanner;
        this.files = files;
        this.json = json;
        this.clock = clock;
        this.checklistItems = List.copyOf(checklistItems);
    }

    /** The configured checklist (illustrative until MOP gives its inspection form). */
    public List<String> checklist() {
        return checklistItems;
    }

    /** Final inspections (arts. 38-39), works in progress (art. 37) and open enforcement cases (Law 1/2025). */
    @Transactional(readOnly = true)
    public List<AgendaItem> agenda(Caller caller) {
        requireInspector(caller);
        List<AgendaItem> out = new ArrayList<>();
        for (Application a : applications.findByStatusIn(EnumSet.of(ApplicationStatus.INSPECTION_REQUESTED, ApplicationStatus.WORKS))) {
            if (a.getStatus() == ApplicationStatus.INSPECTION_REQUESTED) {
                LocalDate date = inspections.shown(a.getId()).map(i -> i.getScheduledFor()).orElse(null);
                out.add(new AgendaItem(ItemKind.INSPECTION, a.getId(), null, a.getReference(), a.getParcelCadastralId(),
                        a.getWorkType(), date));
            } else {
                out.add(new AgendaItem(ItemKind.WORKS, a.getId(), null, a.getReference(), a.getParcelCadastralId(),
                        a.getWorkType(), a.getWorksStartedOn()));
            }
        }
        for (EnforcementCase c : enforcementCases.findAllByOrderByStopOrderOnDescReferenceDesc()) {
            if (c.getStatus() == EnforcementCase.Status.LAPSED || c.getStatus() == EnforcementCase.Status.CLOSED) continue;
            out.add(new AgendaItem(ItemKind.ENFORCEMENT, c.getApplicationId(), c.getId(), c.getReference(),
                    c.getParcelCadastralId(), c.getFinding().name(), c.getStopOrderOn()));
        }
        // inspections first, by date; then the rest
        out.sort(java.util.Comparator.comparing((AgendaItem i) -> i.kind().ordinal())
                .thenComparing(AgendaItem::date, java.util.Comparator.nullsLast(java.util.Comparator.naturalOrder())));
        return out;
    }

    /** Stores a visit once (the phone's id); a repeated sync returns what is stored. May start a stop order. */
    @Transactional
    public VisitView saveVisit(UUID id, VisitRequest r, Caller caller) {
        requireInspector(caller);
        var existing = visits.findById(id);
        if (existing.isPresent()) return view(existing.get(), caller);

        String parcel = r.parcelCadastralId();
        if (r.applicationId() != null) {
            parcel = applications.findById(r.applicationId()).orElseThrow(() -> new NoSuchElementException("err.applicationNotFound"))
                    .getParcelCadastralId();
        } else if (r.enforcementCaseId() != null) {
            parcel = enforcementCases.findById(r.enforcementCaseId()).orElseThrow(() -> new NoSuchElementException("err.enf.notFound"))
                    .getParcelCadastralId();
        }
        if (parcel == null || !parcel.strip().toUpperCase().matches("[A-Z]{3}-[A-Z]{3}-\\d{5}")) {
            throw new IllegalArgumentException("val.cadastral");
        }
        Map<String, String> checklist = r.checklist() == null ? Map.of() : r.checklist();
        if (!checklistItems.containsAll(checklist.keySet()) || !RESULTS.containsAll(checklist.values())) {
            throw new IllegalArgumentException("err.visit.checklist");
        }
        if (r.visitedAt() == null || r.visitedAt().isAfter(Instant.now(clock).plusSeconds(3600))) {
            throw new IllegalArgumentException("err.visit.time");
        }
        if ((r.latitude() == null) != (r.longitude() == null)
                || (r.latitude() != null && (r.latitude().abs().compareTo(BigDecimal.valueOf(90)) > 0
                        || r.longitude().abs().compareTo(BigDecimal.valueOf(180)) > 0))) {
            throw new IllegalArgumentException("err.visit.location");
        }
        SiteVisit v = visits.save(new SiteVisit(id, r.applicationId(), r.enforcementCaseId(), parcel.strip().toUpperCase(),
                caller.subject(), r.visitedAt(), Instant.now(clock), r.latitude(), r.longitude(), r.accuracyM(),
                json.writeValueAsString(new LinkedHashMap<>(checklist)), blankToNull(r.notes())));

        // Law 1/2025 art. 4: an unlicensed (or non-conforming) site found on the visit: the stop order starts here
        if (r.stopOrder() != null && r.enforcementCaseId() == null) {
            String licenceRef = r.applicationId() == null ? null
                    : applications.findById(r.applicationId()).map(Application::getReference).orElse(null);
            var opened = enforcement.open(v.getParcelCadastralId(), r.stopOrder().location(), r.stopOrder().finding(),
                    r.stopOrder().description(), licenceRef, caller);
            v.linkEnforcement(opened.id());
        }
        if (v.getApplicationId() != null) {
            audit.record(v.getApplicationId(), caller.actor(), "ev.siteVisit", null, "DL 9/2022, art. 37.º");
        }
        if (v.getEnforcementCaseId() != null) enforcement.noteVisit(v.getEnforcementCaseId(), caller);
        return view(v, caller);
    }

    /** Stores a photo once (the phone's id): size, virus check, JPEG / PNG only, EXIF dropped by re-encoding. */
    @Transactional
    public PhotoView savePhoto(UUID visitId, UUID photoId, byte[] content, Instant takenAt, BigDecimal latitude,
                               BigDecimal longitude, Caller caller) {
        requireInspector(caller);
        SiteVisit v = visits.findById(visitId).orElseThrow(() -> new NoSuchElementException("err.visit.notFound"));
        var existing = photos.findById(photoId);
        if (existing.isPresent()) return photoView(existing.get());
        if (content.length == 0 || content.length > files.maxBytes()) throw new IllegalArgumentException("err.fileTooLarge");
        String threat = scanner.findThreat(content);
        if (threat != null) throw new IllegalArgumentException("err.fileInfected");
        FileType type = FileType.detect(content).filter(t -> t != FileType.PDF)
                .orElseThrow(() -> new IllegalArgumentException("err.visit.photoType"));
        byte[] clean = withoutMetadata(content, type);
        String key = "visits/" + v.getId() + "/" + UUID.randomUUID(); // opaque (rule 6)
        store.putInTransaction(key, clean, type.contentType);
        VisitPhoto p = photos.save(new VisitPhoto(photoId, v.getId(), key, type.contentType, clean.length, sha256(clean),
                takenAt == null ? Instant.now(clock) : takenAt, latitude, longitude));
        return photoView(p);
    }

    @Transactional(readOnly = true)
    public List<VisitView> forApplication(UUID applicationId, Caller caller) {
        requireStaff(caller);
        return visits.findByApplicationIdOrderByVisitedAtDesc(applicationId).stream().map(v -> view(v, caller)).toList();
    }

    @Transactional(readOnly = true)
    public List<VisitView> forEnforcementCase(UUID caseId, Caller caller) {
        requireStaff(caller);
        return visits.findByEnforcementCaseIdOrderByVisitedAtDesc(caseId).stream().map(v -> view(v, caller)).toList();
    }

    @Transactional(readOnly = true)
    public Photo photo(UUID photoId, Caller caller) {
        requireStaff(caller);
        VisitPhoto p = photos.findById(photoId).orElseThrow(() -> new NoSuchElementException("err.visit.notFound"));
        try (var in = store.get(p.getStorageKey())) {
            return new Photo(p.getContentType(), in.readAllBytes());
        } catch (IOException e) {
            throw new tl.elisensa.shared.ServiceUnavailableException("err.storageUnavailable", e);
        }
    }

    // ---- helpers ---------------------------------------------------------------------------------------------

    /** Re-encodes the pixels only: EXIF and other metadata blocks are not copied (privacy, owner's choice). */
    static byte[] withoutMetadata(byte[] content, FileType type) {
        try {
            BufferedImage img = ImageIO.read(new ByteArrayInputStream(content));
            if (img == null) throw new IllegalArgumentException("err.visit.photoType");
            if (type == FileType.JPEG && img.getColorModel().hasAlpha()) {
                BufferedImage rgb = new BufferedImage(img.getWidth(), img.getHeight(), BufferedImage.TYPE_INT_RGB);
                rgb.getGraphics().drawImage(img, 0, 0, null);
                img = rgb;
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            if (!ImageIO.write(img, type == FileType.PNG ? "png" : "jpg", out)) throw new IllegalArgumentException("err.visit.photoType");
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalArgumentException("err.visit.photoType", e);
        }
    }

    private VisitView view(SiteVisit v, Caller caller) {
        Map<String, String> checklist = json.readValue(v.getChecklist(), new TypeReference<LinkedHashMap<String, String>>() {});
        String emb = v.getEnforcementCaseId() == null ? null
                : enforcementCases.findById(v.getEnforcementCaseId()).map(EnforcementCase::getReference).orElse(null);
        return new VisitView(v.getId(), v.getApplicationId(), v.getEnforcementCaseId(), emb, v.getParcelCadastralId(),
                v.getVisitedAt(), v.getReceivedAt(), v.getLatitude(), v.getLongitude(), v.getAccuracyM(), checklist,
                v.getNotes(), caller.subject().equals(v.getInspector()),
                photos.findByVisitIdOrderByTakenAtAsc(v.getId()).stream().map(InspectorService::photoView).toList());
    }

    private static PhotoView photoView(VisitPhoto p) {
        return new PhotoView(p.getId(), p.getTakenAt(), p.getLatitude(), p.getLongitude());
    }

    private static String sha256(byte[] b) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(b));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }

    /** Inspectors are MOP technicians (ADR 0019). */
    private static void requireInspector(Caller caller) {
        if (!caller.technician()) throw new AccessDeniedException("err.forbidden");
    }

    private static void requireStaff(Caller caller) {
        if (!caller.technician() && !caller.director() && !caller.headOfService()) throw new AccessDeniedException("err.forbidden");
    }
}
