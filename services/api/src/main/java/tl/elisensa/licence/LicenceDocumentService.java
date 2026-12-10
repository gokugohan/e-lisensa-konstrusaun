package tl.elisensa.licence;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.UUID;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState;
import org.apache.pdfbox.util.Matrix;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tl.elisensa.applications.Application;
import tl.elisensa.applications.ApplicationRepository;
import tl.elisensa.applications.ApplicationService;
import tl.elisensa.applications.ApplicationStatus;
import tl.elisensa.applications.DocumentIssued;
import tl.elisensa.documents.DocumentStore;
import tl.elisensa.shared.PdfKit;
import tl.elisensa.audit.AuditService;
import tl.elisensa.security.Caller;

/**
 * The licence document (DL 9/2022 art. 26) and the site notice (art. 27) as PDF, and the public licence check (R11).
 * Official documents are bilingual Tetum / Portuguese, Tetum first (rule 3); while this is a pilot they are marked
 * SPECIMEN and carry no coat of arms or ministry logo (rule 7). Public outputs show the holder's initials only (rule 6).
 */
@Service
public class LicenceDocumentService {

    /** Statuses in which a licence has been issued and the documents exist. */
    static final Set<ApplicationStatus> ISSUED = EnumSet.of(ApplicationStatus.LICENCE_ISSUED, ApplicationStatus.WORKS,
            ApplicationStatus.INSPECTION_REQUESTED, ApplicationStatus.INSPECTION_APPROVED, ApplicationStatus.COMPLETED);
    /** Statuses in which the construction licence is still in force (completed works have a use licence instead). */
    static final Set<ApplicationStatus> VALID = EnumSet.of(ApplicationStatus.LICENCE_ISSUED, ApplicationStatus.WORKS,
            ApplicationStatus.INSPECTION_REQUESTED, ApplicationStatus.INSPECTION_APPROVED);

    enum Kind { LICENCE, SITE_NOTICE, USE_LICENCE }
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.ROOT);
    private static final Map<String, String[]> WORK = Map.of(
            "new", new String[] {"Konstrusaun foun", "Construção nova"},
            "extension", new String[] {"Aumentu", "Ampliação"},
            "alteration", new String[] {"Alterasaun", "Alteração"},
            "demolition", new String[] {"Demolisaun", "Demolição"},
            "change-use", new String[] {"Muda utilizasaun", "Alteração de utilização"});
    private static final Map<String, String[]> USE = Map.of(
            "residential", new String[] {"Uma-kain", "Habitação"},
            "commercial", new String[] {"Komérsiu", "Comércio"},
            "mixed", new String[] {"Mistu", "Misto"},
            "industrial", new String[] {"Indústria", "Indústria"},
            "public", new String[] {"Públiku", "Público"});

    /** What anyone may see when checking a licence (QR code or number): no names, initials only. */
    public record PublicLicence(String licenceNumber, String state, String holderInitials, String parcelCadastralId,
                                String workType, String buildingUse, LocalDate issuedOn,
                                String useLicenceNumber, LocalDate useLicenceIssuedOn,
                                /** SHA-256 of the archived PDFs: anyone can check that a copy is the original. */
                                String licenceSha256, String useLicenceSha256) {}

    private final ApplicationService applications;
    private final ApplicationRepository repo;
    private final AuditService audit;
    private final String publicUrl;
    private final IssuedDocumentRepository archive;
    private final DocumentStore store;
    private final java.time.Clock clock;

    public LicenceDocumentService(ApplicationService applications, ApplicationRepository repo, AuditService audit,
                                  @Value("${elisensa.public-url:http://localhost:5173}") String publicUrl,
                                  IssuedDocumentRepository archive, DocumentStore store, java.time.Clock clock) {
        this.archive = archive;
        this.store = store;
        this.clock = clock;
        this.applications = applications;
        this.repo = repo;
        this.audit = audit;
        this.publicUrl = publicUrl.replaceAll("/+$", "");
    }

    @Transactional(readOnly = true)
    public PublicLicence verify(String licenceNumber) {
        // The QR code of a use licence (art. 43) points here with the use licence number.
        Application a = repo.findByLicenceNumber(licenceNumber)
                .or(() -> repo.findByUseLicenceNumber(licenceNumber))
                .orElseThrow(() -> new NoSuchElementException("err.licenceNotFound"));
        String state = a.getEmbargoReference() != null ? "EMBARGOED" // Law 1/2025 art. 4: works stopped
                : VALID.contains(a.getStatus()) ? "VALID" : a.getStatus().name(); // COMPLETED, LAPSED
        return new PublicLicence(a.getLicenceNumber(), state, initials(a.getApplicantName()), a.getParcelCadastralId(),
                a.getWorkType(), a.getBuildingUse(), a.getLicenceIssuedOn(), a.getUseLicenceNumber(),
                a.getUseLicenceIssuedOn(),
                archive.findByApplicationIdAndKind(a.getId(), Kind.LICENCE).map(IssuedDocument::getSha256).orElse(null),
                archive.findByApplicationIdAndKind(a.getId(), Kind.USE_LICENCE).map(IssuedDocument::getSha256).orElse(null));
    }

    // Not read-only: a licence issued before archiving existed is archived on its first download.
    @Transactional
    public Pdf licence(UUID applicationId, Caller caller) {
        Application a = issued(applicationId, caller);
        return archived(a, Kind.LICENCE, a.getLicenceNumber() + ".pdf");
    }

    @Transactional
    public Pdf siteNotice(UUID applicationId, Caller caller) {
        Application a = issued(applicationId, caller);
        return archived(a, Kind.SITE_NOTICE, a.getLicenceNumber() + "-avizu-obra.pdf");
    }

    /** Art. 43: the use licence, once issued. */
    @Transactional
    public Pdf useLicence(UUID applicationId, Caller caller) {
        Application a = applications.requireReadable(applicationId, caller);
        if (a.getUseLicenceNumber() == null) throw new IllegalStateException("err.noUseLicence");
        return archived(a, Kind.USE_LICENCE, a.getUseLicenceNumber() + ".pdf");
    }

    public record Pdf(String fileName, byte[] content, String sha256) {}

    /**
     * Archives the official PDFs when they are issued, in the issuing transaction: the licence with its site notice
     * (arts. 26, 27), or the use licence (art. 43). If rendering or storing fails, the issue fails too (fail closed).
     */
    @EventListener
    @Transactional
    public void onIssued(DocumentIssued event) {
        Application a = applications.byId(event.applicationId());
        if (event.kind() == DocumentIssued.Kind.LICENCE) {
            archive(a, Kind.LICENCE);
            archive(a, Kind.SITE_NOTICE);
        } else {
            archive(a, Kind.USE_LICENCE);
        }
    }

    /** The archived bytes, exactly as issued; never rebuilt once archived. */
    private Pdf archived(Application a, Kind kind, String fileName) {
        IssuedDocument d = archive.findByApplicationIdAndKind(a.getId(), kind).orElseGet(() -> archive(a, kind));
        try (var in = store.get(d.getStorageKey())) {
            return new Pdf(fileName, in.readAllBytes(), d.getSha256());
        } catch (java.io.IOException e) {
            throw new tl.elisensa.shared.ServiceUnavailableException("err.storageUnavailable", e);
        }
    }

    private IssuedDocument archive(Application a, Kind kind) {
        byte[] pdf = render(a, kind);
        String key = "issued/" + a.getId() + "/" + UUID.randomUUID(); // opaque key, no names or numbers (rule 6)
        store.putInTransaction(key, pdf, "application/pdf");
        return archive.save(new IssuedDocument(a.getId(), kind, key, sha256(pdf), pdf.length, clock.instant()));
    }

    static String sha256(byte[] content) {
        try {
            return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(content));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    // ---- rendering ---------------------------------------------------------------------------

    private byte[] render(Application a, Kind kind) {
        boolean siteNotice = kind == Kind.SITE_NOTICE;
        boolean useLicence = kind == Kind.USE_LICENCE;
        String number = useLicence ? a.getUseLicenceNumber() : a.getLicenceNumber();
        String url = publicUrl + "/verify/" + number;
        String conditions = conditions(a);
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            var regular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            var bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
            float w = page.getMediaBox().getWidth();
            float h = page.getMediaBox().getHeight();
            try (PDPageContentStream c = new PDPageContentStream(doc, page)) {
                PdfKit.watermark(c, bold, w, h);
                PdfKit.Writer t = new PdfKit.Writer(c, 56, h - 64);
                t.line(bold, 10, "Ministériu Obras Públikas  /  Ministério das Obras Públicas");
                t.gap(18);
                if (siteNotice) {
                    t.line(bold, 26, "AVIZU OBRA");
                    t.line(bold, 18, "AVISO DE OBRA");
                } else if (useLicence) {
                    t.line(bold, 22, "LISENSA UTILIZASAUN");
                    t.line(bold, 16, "LICENÇA DE UTILIZAÇÃO");
                } else {
                    t.line(bold, 22, "LISENSA KONSTRUSAUN");
                    t.line(bold, 16, "LICENÇA DE CONSTRUÇÃO");
                }
                t.gap(10);
                String article = siteNotice ? "27" : useLicence ? "43" : "26";
                t.line(regular, 9, "Dekretu-Lei 9/2022, art. " + article + ".º  /  Decreto-Lei n.º 9/2022, art. " + article + ".º");
                t.gap(18);
                if (useLicence) {
                    t.field(regular, bold, "Númeru lisensa / N.º da licença", a.getUseLicenceNumber()); // title says "use licence"
                    t.field(regular, bold, "Data emisaun / Data de emissão", DATE.format(a.getUseLicenceIssuedOn()));
                    t.field(regular, bold, "Lisensa konstrusaun / Licença de construção", a.getLicenceNumber());
                } else {
                    t.field(regular, bold, "Númeru lisensa / N.º da licença", a.getLicenceNumber());
                    t.field(regular, bold, "Data emisaun / Data de emissão", DATE.format(a.getLicenceIssuedOn()));
                }
                t.field(regular, bold, "Na'in lisensa / Titular",
                        siteNotice && applications.rulesOf(a).siteNoticeHolder() == tl.elisensa.rules.RuleSet.HolderOnNotice.INITIALS
                                ? initials(a.getApplicantName()) : a.getApplicantName()); // Q10, art. 27
                t.field(regular, bold, "Númeru kadastrál / N.º cadastral", a.getParcelCadastralId());
                String[] work = WORK.getOrDefault(a.getWorkType(), new String[] {a.getWorkType(), a.getWorkType()});
                String[] use = USE.getOrDefault(a.getBuildingUse(), new String[] {a.getBuildingUse(), a.getBuildingUse()});
                t.field(regular, bold, "Tipu obra / Tipo de obra", work[0] + " / " + work[1]);
                t.field(regular, bold, "Utilizasaun / Utilização", use[0] + " / " + use[1]);
                t.field(regular, bold, "Andar / Pisos", String.valueOf(a.getFloors()));
                t.field(regular, bold, "Área bruta / Área bruta de construção", a.getGrossAreaM2().stripTrailingZeros().toPlainString() + " m²");
                t.field(regular, bold, "Rejime / Regime", "SIMPLIFIED".equals(a.getRegime())
                        ? "Simplifikadu / Simplificado (art. 11.º)" : "Kompletu / Completo");
                if (!useLicence) {
                    int months = applications.worksMonths(a);
                    t.field(regular, bold, "Prazu obra / Prazo da obra (art. 25.º)", months + " fulan / " + months + (months == 1 ? " mês" : " meses"));
                }
                if (useLicence) {
                    t.gap(10);
                    t.wrapped(regular, 9, "Vistoria final aprova ona obra (art. 39.º). Edifísiu bele uza tuir utilizasaun "
                            + "iha leten (art. 43.º).", w - 112);
                    t.wrapped(regular, 9, "A vistoria final aprovou a obra (art. 39.º). O edifício pode ser utilizado "
                            + "para o fim indicado (art. 43.º).", w - 112);
                } else if (!siteNotice) {
                    t.gap(10);
                    t.line(bold, 10, "Kondisaun / Condições");
                    t.wrapped(regular, 10, conditions.isBlank() ? "—" : conditions, w - 112);
                    t.gap(10);
                    t.wrapped(regular, 9, "Obra tenke hahú iha loron servisu 90 nia laran hafoin emisaun; se lae, lisensa kaduka "
                            + "(art. 30.º). Avizu obra tenke tau iha fatin obra iha loron 10 nia laran (art. 27.º).", w - 112);
                    t.wrapped(regular, 9, "As obras devem iniciar-se no prazo de 90 dias úteis após a emissão, sob pena de "
                            + "caducidade (art. 30.º). O aviso de obra deve ser afixado no local em 10 dias (art. 27.º).", w - 112);
                }
                PdfKit.qr(c, url, w - 56 - 120, 64, 120);
                c.beginText();
                c.setFont(regular, 7);
                c.newLineAtOffset(w - 56 - 120, 54);
                c.showText(url);
                c.endText();
                c.beginText();
                c.setFont(regular, 8);
                c.newLineAtOffset(56, 64);
                c.showText("Verifika lisensa / Verificar a licença: " + url);
                c.endText();
                c.beginText();
                c.setFont(bold, 8);
                c.newLineAtOffset(56, 52);
                c.showText("ESPÉSIMEN - la'ós dokumentu ofisiál  /  ESPÉCIME - não é um documento oficial");
                c.endText();
            }
            doc.getDocumentInformation().setTitle((siteNotice ? "Avizu obra / Aviso de obra "
                    : useLicence ? "Lisensa utilizasaun / Licença de utilização " : "Lisensa / Licença ") + number + " (SPECIMEN)");
            doc.save(out);
            return out.toByteArray();
        } catch (IOException | WriterException e) {
            throw new IllegalStateException("err.documentRender", e);
        }
    }

    // ---- helpers -----------------------------------------------------------------------------

    private Application issued(UUID id, Caller caller) {
        Application a = applications.requireReadable(id, caller);
        if (a.getLicenceNumber() == null || !ISSUED.contains(a.getStatus())) throw new IllegalStateException("err.noLicence");
        return a;
    }

    /** The Director-General's conditions, as written with the approval (art. 20). */
    private String conditions(Application a) {
        return audit.timeline(a.getId()).stream()
                .filter(e -> e.getEventKey().equals("ev.licenceApproved"))
                .map(e -> e.getNote() == null ? "" : e.getNote())
                .reduce((first, last) -> last).orElse("");
    }

    /** "Ana Maria Ximenes" -> "A. M. X." (rule 6). */
    static String initials(String name) {
        if (name == null || name.isBlank()) return "—";
        StringBuilder b = new StringBuilder();
        for (String part : name.strip().split("\\s+")) {
            b.append(Character.toChars(Character.toUpperCase(part.codePointAt(0)))).append(". ");
        }
        return b.toString().strip();
    }
}
