package tl.elisensa.enforcement;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tl.elisensa.security.Caller;
import tl.elisensa.shared.PdfKit;

/**
 * The stop-order notice (Law 1/2025 art. 4), posted on site and handed to whoever is building (owner's choice: the
 * offender may have no account). Bilingual Tetum / Portuguese, SPECIMEN, no coat of arms (rule 7), no names (rule 6);
 * the QR code opens the public status page.
 */
@Component
public class StopOrderNotice {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.ROOT);
    private static final Map<Offence, String[]> FINDING = Map.of(
            Offence.NO_LICENCE, new String[] {"Obra la iha lisensa", "Obra sem licença"},
            Offence.NOT_AS_APPROVED, new String[] {"Obra la tuir projetu aprovadu", "Obra em desacordo com o projeto aprovado"},
            Offence.USE_WITHOUT_USE_LICENCE, new String[] {"Uza edifísiu la iha lisensa utilizasaun", "Utilização sem licença de utilização"},
            Offence.NO_SITE_NOTICE_OR_LOGBOOK, new String[] {"La iha avizu obra ka livru obra", "Falta de aviso de obra ou livro de obra"},
            Offence.FALSE_DECLARATION, new String[] {"Deklarasaun falsu", "Declarações falsas"});

    private final EnforcementService service;
    private final String publicUrl;

    public StopOrderNotice(EnforcementService service, @Value("${elisensa.public-url:http://localhost:5173}") String publicUrl) {
        this.service = service;
        this.publicUrl = publicUrl.replaceAll("/+$", "");
    }

    public record Pdf(String fileName, byte[] content) {}

    /** "US$ 1,500" (as on the screens); cents only when there are any. */
    static String usd(java.math.BigDecimal v) {
        return "US$ " + new java.text.DecimalFormat("#,##0.##", java.text.DecimalFormatSymbols.getInstance(Locale.ROOT)).format(v);
    }

    /**
     * The fine notice (DL 9/2022 art. 46), handed to the offender: amount, the legal range, the payment reference, how
     * to pay or contest. It carries the offender's name (it is addressed to them); staff download it only.
     */
    @Transactional(readOnly = true)
    public Pdf fineNotice(UUID fineId, Caller caller) {
        Fine f = service.fineOf(fineId, caller);
        EnforcementCase c = service.get(f.getCaseId());
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            var regular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            var bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
            float w = page.getMediaBox().getWidth();
            float h = page.getMediaBox().getHeight();
            try (PDPageContentStream s = new PDPageContentStream(doc, page)) {
                PdfKit.watermark(s, bold, w, h);
                PdfKit.Writer t = new PdfKit.Writer(s, 56, h - 64);
                t.line(bold, 10, "Ministériu Obras Públikas  /  Ministério das Obras Públicas");
                t.gap(18);
                t.line(bold, 24, "NOTIFIKASAUN MULTA");
                t.line(bold, 18, "NOTIFICAÇÃO DE COIMA");
                t.gap(10);
                t.line(regular, 9, "Dekretu-Lei 9/2022, art. 46.º  /  Decreto-Lei n.º 9/2022, art. 46.º");
                t.gap(18);
                t.field(regular, bold, "Ba / A", f.getOffenderName());
                t.field(regular, bold, "Kazu / Processo", c.getReference() + " (" + c.getParcelCadastralId() + ")");
                String[] o = FINDING.get(f.getOffence());
                t.field(regular, bold, "Infrasaun / Infração", o[0]);
                t.field(regular, bold, "", o[1]);
                t.field(regular, bold, "Montante / Montante", usd(f.getAmountUsd()));
                t.field(regular, bold, "Limite legál / Limites legais", usd(f.getMinUsd()) + " - " + usd(f.getMaxUsd())
                        + (f.isCompany() ? "  (empreza / empresa)" : ""));
                t.field(regular, bold, "Data / Data", DATE.format(f.getIssuedOn()));
                t.field(regular, bold, "Referénsia pagamentu / Referência", f.getPaymentReference());
                t.gap(14);
                t.wrapped(regular, 10, "Selu iha banku ka Tezouru ho referénsia pagamentu ne'e. Ita bele kontesta multa iha tribunál "
                        + "(art. 46.º(14)).", w - 112);
                t.wrapped(regular, 10, "Pague no banco ou no Tesouro indicando a referência de pagamento. A coima pode ser impugnada "
                        + "judicialmente (art. 46.º(14)).", w - 112);
                s.beginText();
                s.setFont(bold, 8);
                s.newLineAtOffset(56, 52);
                s.showText("ESPÉSIMEN - la'ós dokumentu ofisiál  /  ESPÉCIME - não é um documento oficial");
                s.endText();
            }
            doc.getDocumentInformation().setTitle("Notifikasaun multa / Notificação de coima " + f.getPaymentReference() + " (SPECIMEN)");
            doc.save(out);
            return new Pdf(f.getPaymentReference() + ".pdf", out.toByteArray());
        } catch (IOException e) {
            throw new IllegalStateException("err.documentRender", e);
        }
    }

    @Transactional(readOnly = true)
    public Pdf render(UUID id, Caller caller) {
        service.find(id, caller); // staff only
        EnforcementCase c = service.get(id);
        String url = publicUrl + "/stop-orders/" + c.getReference();
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            var regular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            var bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
            float w = page.getMediaBox().getWidth();
            float h = page.getMediaBox().getHeight();
            try (PDPageContentStream s = new PDPageContentStream(doc, page)) {
                PdfKit.watermark(s, bold, w, h);
                PdfKit.Writer t = new PdfKit.Writer(s, 56, h - 64);
                t.line(bold, 10, "Ministériu Obras Públikas  /  Ministério das Obras Públicas");
                t.gap(18);
                t.line(bold, 26, "AUTU EMBARGU");
                t.line(bold, 18, "AUTO DE EMBARGO");
                t.gap(10);
                t.line(regular, 9, "Lei 1/2025, art. 4.º e 5.º  /  Lei n.º 1/2025, artigos 4.º e 5.º");
                t.gap(18);
                t.field(regular, bold, "Referénsia / Referência", c.getReference());
                t.field(regular, bold, "Data / Data", DATE.format(c.getStopOrderOn()));
                t.field(regular, bold, "Númeru kadastrál / N.º cadastral", c.getParcelCadastralId());
                t.field(regular, bold, "Fatin / Local", c.getLocation());
                String[] f = FINDING.get(c.getFinding());
                t.field(regular, bold, "Razaun / Fundamento", f[0]);
                t.field(regular, bold, "", f[1]);
                t.gap(14);
                t.wrapped(bold, 11, "Obra tenke para kedas. Kontinua obra hafoin embargu bele hetan multa no demolisaun.", w - 112);
                t.wrapped(bold, 11, "As obras devem parar de imediato. A continuação após o embargo pode dar lugar a coima e demolição.", w - 112);
                t.gap(8);
                t.wrapped(regular, 9, "Embargu ne'e sei kaduka se xefe servisu la konfirma iha loron servisu 7 nia laran (art. 5.º(3)). "
                        + "Haree estadu iha kódigu QR.", w - 112);
                t.wrapped(regular, 9, "Este embargo caduca se não for confirmado pelo chefe de serviço no prazo de 7 dias úteis "
                        + "(art. 5.º(3)). Consulte o estado pelo código QR.", w - 112);
                PdfKit.qr(s, url, w - 56 - 120, 64, 120);
                s.beginText();
                s.setFont(regular, 8);
                s.newLineAtOffset(56, 64);
                s.showText("Estadu / Estado: " + url);
                s.endText();
                s.beginText();
                s.setFont(bold, 8);
                s.newLineAtOffset(56, 52);
                s.showText("ESPÉSIMEN - la'ós dokumentu ofisiál  /  ESPÉCIME - não é um documento oficial");
                s.endText();
            }
            doc.getDocumentInformation().setTitle("Autu embargu / Auto de embargo " + c.getReference() + " (SPECIMEN)");
            doc.save(out);
            return new Pdf(c.getReference() + "-embargu.pdf", out.toByteArray());
        } catch (IOException | com.google.zxing.WriterException e) {
            throw new IllegalStateException("err.documentRender", e);
        }
    }
}
