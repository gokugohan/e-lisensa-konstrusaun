package tl.elisensa.documents;

import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tl.elisensa.applications.Application;
import tl.elisensa.applications.ApplicationService;
import tl.elisensa.applications.ApplicationStatus;
import tl.elisensa.audit.AuditService;
import tl.elisensa.security.Caller;

/**
 * Documents of an application (DL 9/2022 arts. 10(2), 12 for the application; art. 17 for the technical designs).
 * Every file is checked before it is kept: size, real type from its bytes, and a virus scan (fail closed).
 * The applicant uploads to their own application while that stage is open; the applicant and MOP staff read.
 */
@Service
public class DocumentService {

    private static final Logger log = LoggerFactory.getLogger(DocumentService.class);

    /** When each stage's documents can be uploaded. */
    private static final Map<Integer, Set<ApplicationStatus>> OPEN = Map.of(
            1, Set.of(ApplicationStatus.DRAFT, ApplicationStatus.WAITING_APPLICANT),   // arts. 10, 13(3)
            2, Set.of(ApplicationStatus.PRELIM_APPROVED),                             // art. 16(1)
            3, Set.of(ApplicationStatus.LICENCE_APPROVED),                            // arts. 21(3), 24
            4, Set.of(ApplicationStatus.WORKS));                                      // art. 38 (and again after corrections, art. 39)
    private static final Map<Integer, String> ARTICLE = Map.of(
            1, "DL 9/2022, art. 10.º(2)", 2, "DL 9/2022, art. 17.º", 3, "DL 9/2022, art. 24.º", 4, "DL 9/2022, art. 38.º");

    public record DocumentView(UUID id, String kind, int stage, String fileName, String contentType, long sizeBytes,
                               String sha256, java.time.Instant uploadedOn) {}

    public record Download(String fileName, String contentType, long sizeBytes, InputStream content) {}

    private final DocumentRepository documents;
    private final DocumentStore store;
    private final VirusScanner scanner;
    private final ApplicationService applications;
    private final AuditService audit;
    private final FileProperties files;
    private final FileProperties.DocumentKinds kinds;
    private final Clock clock;

    public DocumentService(DocumentRepository documents, DocumentStore store, VirusScanner scanner,
                           ApplicationService applications, AuditService audit, FileProperties files,
                           FileProperties.DocumentKinds kinds, Clock clock) {
        this.documents = documents;
        this.store = store;
        this.scanner = scanner;
        this.applications = applications;
        this.audit = audit;
        this.files = files;
        this.kinds = kinds;
        this.clock = clock;
    }

    @Transactional
    public DocumentView upload(UUID applicationId, String kind, String originalName, byte[] content, Caller caller) {
        Application a = applications.requireOwner(applicationId, caller);
        Integer configured = kinds.kinds().get(kind);
        if (configured == null) throw new IllegalArgumentException("err.documentKind");
        // Art. 11: the simplified regime has one design stage, so its stage-2 documents go with the application.
        int stage = configured == 2 && "SIMPLIFIED".equals(applications.regimeOf(a)) ? 1 : configured;
        if (!OPEN.getOrDefault(stage, Set.of()).contains(a.getStatus())) throw new IllegalStateException("err.documentNotNow");
        if (content.length == 0) throw new IllegalArgumentException("err.fileEmpty");
        if (content.length > files.maxBytes()) throw new IllegalArgumentException("err.fileTooLarge");
        // Scan everything first, whatever its type, so a threat is always reported as one.
        String threat = scanner.findThreat(content);
        if (threat != null) {
            // Not stored. Logged without personal data: the application id is opaque, the file name is left out.
            log.warn("Upload refused: virus scanner found {} (application {})", threat, applicationId);
            throw new IllegalArgumentException("err.fileInfected");
        }
        FileType type = FileType.detect(content).orElseThrow(() -> new IllegalArgumentException("err.fileType"));

        String key = applicationId + "/" + UUID.randomUUID();
        store.putInTransaction(key, content, type.contentType);
        Document d = documents.save(new Document(applicationId, kind, stage, safeName(originalName, type),
                type.contentType, content.length, sha256(content), key, clock.instant(), caller.subject()));
        audit.record(applicationId, caller.actor(), "ev.documentUploaded", kind, ARTICLE.get(stage));
        return view(d);
    }

    /**
     * The applicant removes a wrong upload while its stage is still open (DL 9/2022 arts. 10(2), 17); uploading again
     * replaces it. Kept in the audit trail; ignored by lists, checklists and downloads from then on.
     */
    @Transactional
    public void remove(UUID applicationId, UUID documentId, Caller caller) {
        Application a = applications.requireOwner(applicationId, caller);
        Document d = documents.findByIdAndApplicationIdAndRemovedOnIsNull(documentId, applicationId)
                .orElseThrow(() -> new NoSuchElementException("err.documentNotFound"));
        int stage = d.getStage();
        if (!OPEN.getOrDefault(stage, Set.of()).contains(a.getStatus())) throw new IllegalStateException("err.documentNotNow");
        d.remove(clock.instant(), caller.subject());
        audit.record(applicationId, caller.actor(), "ev.documentRemoved", d.getKind(), ARTICLE.get(stage));
    }

    @Transactional(readOnly = true)
    public List<DocumentView> list(UUID applicationId, Caller caller) {
        applications.requireReadable(applicationId, caller);
        return documents.findByApplicationIdAndRemovedOnIsNullOrderByStageAscKindAscUploadedOnAsc(applicationId).stream()
                .map(DocumentService::view).toList();
    }

    @Transactional(readOnly = true)
    public Download download(UUID applicationId, UUID documentId, Caller caller) {
        applications.requireReadable(applicationId, caller);
        Document d = documents.findByIdAndApplicationIdAndRemovedOnIsNull(documentId, applicationId)
                .orElseThrow(() -> new NoSuchElementException("err.documentNotFound"));
        return new Download(d.getFileName(), d.getContentType(), d.getSizeBytes(), store.get(d.getObjectKey()));
    }

    /**
     * Documents a consulted body may see (configured list, rule 6). The caller must already have checked that the
     * consultation is addressed to the body (ConsultationService).
     */
    @Transactional(readOnly = true)
    public List<DocumentView> listSharedWithBodies(UUID applicationId) {
        return documents.findByApplicationIdAndRemovedOnIsNullOrderByStageAscKindAscUploadedOnAsc(applicationId).stream()
                .filter(d -> kinds.sharedWithBodies().contains(d.getKind()))
                .map(DocumentService::view).toList();
    }

    @Transactional(readOnly = true)
    public Download downloadSharedWithBodies(UUID applicationId, UUID documentId) {
        Document d = documents.findByIdAndApplicationIdAndRemovedOnIsNull(documentId, applicationId)
                .filter(x -> kinds.sharedWithBodies().contains(x.getKind()))
                .orElseThrow(() -> new NoSuchElementException("err.documentNotFound"));
        return new Download(d.getFileName(), d.getContentType(), d.getSizeBytes(), store.get(d.getObjectKey()));
    }

    private static DocumentView view(Document d) {
        return new DocumentView(d.getId(), d.getKind(), d.getStage(), d.getFileName(), d.getContentType(),
                d.getSizeBytes(), d.getSha256(), d.getUploadedOn());
    }

    /** Keeps the last path segment, printable characters only, max 120; the extension follows the real type. */
    static String safeName(String original, FileType type) {
        String n = original == null ? "" : original;
        n = n.substring(Math.max(n.lastIndexOf('/'), n.lastIndexOf('\\')) + 1);
        n = n.replaceAll("[^\\p{L}\\p{N} ._()-]", "_").strip();
        int dot = n.lastIndexOf('.');
        String base = (dot > 0 ? n.substring(0, dot) : n);
        if (base.isBlank()) base = "document";
        if (base.length() > 110) base = base.substring(0, 110);
        return base + "." + type.name().toLowerCase(java.util.Locale.ROOT).replace("jpeg", "jpg");
    }

    private static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
