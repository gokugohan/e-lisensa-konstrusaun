package tl.elisensa.help;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDDocumentInformation;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageFitWidthDestination;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDDocumentOutline;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem;
import org.springframework.stereotype.Component;

/**
 * Turns a role manual (Markdown) into a print-quality PDF: cover page, table of contents with page numbers, PDF
 * bookmarks, numbered sections, screenshots as captioned figures, tables, notes, running header and "Page x of y"
 * footer, document metadata. Marked as a draft SPECIMEN, with no coat of arms or logo (project rule 7). The document
 * id is the fingerprint of the manual's text, so a printed copy can be matched to its source.
 */
@Component
public class HelpPdf {

    private static final float W = PDRectangle.A4.getWidth();
    private static final float H = PDRectangle.A4.getHeight();
    private static final float LEFT = 64;
    private static final float RIGHT = W - 64;
    private static final float TOP = H - 84;
    private static final float BOTTOM = 72;
    // Same palette as the web app (ADR-0020): navy #17497B, slate ink #0F1828, muted #4E5C6F, amber mark #F9AD26.
    private static final float[] INK = {0.059f, 0.094f, 0.157f};
    private static final float[] MUTED = {0.306f, 0.361f, 0.435f};
    private static final float[] ACCENT = {0.090f, 0.286f, 0.482f};
    private static final float[] BRAND = {0.976f, 0.678f, 0.149f};
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH);

    private final Clock clock;

    public HelpPdf(Clock clock) {
        this.clock = clock;
    }

    private record Heading(String text, int page) {}

    /** One run of text with its style. */
    private record Run(String text, PDFont font) {}

    private final class Doc implements AutoCloseable {
        final PDDocument pdf = new PDDocument();
        final PDFont regular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
        final PDFont bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
        final PDFont italic = new PDType1Font(Standard14Fonts.FontName.HELVETICA_OBLIQUE);
        final PDFont mono = new PDType1Font(Standard14Fonts.FontName.COURIER);
        final List<PDPage> content = new ArrayList<>();
        final List<Heading> headings = new ArrayList<>();
        PDPageContentStream cs;
        float y;
        int figure;

        void newPage() throws IOException {
            if (cs != null) cs.close();
            PDPage p = new PDPage(PDRectangle.A4);
            pdf.addPage(p);
            content.add(p);
            cs = new PDPageContentStream(pdf, p);
            y = TOP;
        }

        void need(float height) throws IOException {
            if (y - height < BOTTOM) newPage();
        }

        @Override
        public void close() throws IOException {
            if (cs != null) cs.close();
            pdf.close();
        }
    }

    public byte[] render(String role, String markdown, Function<String, byte[]> images) {
        String id = "MAN-" + role.toUpperCase(Locale.ROOT) + "-" + fingerprint(markdown);
        String title = markdown.lines().filter(l -> l.startsWith("# ")).findFirst().map(l -> l.substring(2).strip()).orElse(role);
        String version = DATE.format(LocalDate.now(clock));
        try (Doc d = new Doc(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            d.newPage();
            body(d, markdown, images);
            d.cs.close();
            d.cs = null;

            // cover and contents go in front, now that the section pages are known
            PDPage cover = new PDPage(PDRectangle.A4);
            PDPage toc = new PDPage(PDRectangle.A4);
            d.pdf.getPages().insertBefore(cover, d.content.getFirst());
            d.pdf.getPages().insertBefore(toc, d.content.getFirst());
            cover(d, cover, title, id, version);
            contents(d, toc, title);
            int total = d.pdf.getNumberOfPages();
            for (int i = 1; i < total; i++) chrome(d, d.pdf.getPage(i), title, id, version, i + 1, total);
            outline(d, cover, toc);

            PDDocumentInformation info = d.pdf.getDocumentInformation();
            info.setTitle("e-Lisensa — " + title + " (user manual, draft)");
            info.setSubject("User manual for the role: " + title);
            info.setAuthor("Ministério das Obras Públicas (draft for review)");
            info.setCreator("e-Lisensa Konstrusaun");
            info.setKeywords("e-Lisensa; manual; " + role + "; DL 9/2022; Lei 1/2025; " + id);
            d.pdf.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("err.documentRender", e);
        }
    }

    // ---- content -----------------------------------------------------------------------------------------------

    private static final Pattern IMG = Pattern.compile("^!\\[([^\\]]*)]\\(img/([a-z0-9-]+\\.png)\\)$");

    private void body(Doc d, String markdown, Function<String, byte[]> images) throws IOException {
        List<String> lines = markdown.replace("\r\n", "\n").lines().toList();
        int section = 0;
        int i = 0;
        while (i < lines.size()) {
            String line = lines.get(i);
            if (line.isBlank() || line.startsWith("# ")) { i++; continue; } // the title is on the cover
            if (line.startsWith("## ")) {
                section++;
                String text = section + ".  " + line.substring(3).strip().replaceFirst("^\\d+\\.\\s*", "");
                d.need(60);
                if (d.y < TOP) d.y -= 14;
                d.headings.add(new Heading(text, d.content.size() - 1));
                text(d, d.bold, 15, ACCENT, LEFT, d.y, text);
                d.y -= 8;
                d.cs.setStrokingColor(ACCENT[0], ACCENT[1], ACCENT[2]);
                d.cs.setLineWidth(0.8f);
                d.cs.moveTo(LEFT, d.y);
                d.cs.lineTo(RIGHT, d.y);
                d.cs.stroke();
                d.y -= 16;
                i++;
                continue;
            }
            Matcher img = IMG.matcher(line.strip());
            if (img.matches()) {
                figure(d, img.group(1), images.apply(img.group(2)));
                i++;
                continue;
            }
            if (line.startsWith(">")) {
                StringBuilder sb = new StringBuilder();
                while (i < lines.size() && lines.get(i).startsWith(">")) sb.append(lines.get(i++).replaceFirst("^>\\s?", "")).append(' ');
                note(d, sb.toString().strip());
                continue;
            }
            if (line.startsWith("|")) {
                List<List<String>> rows = new ArrayList<>();
                while (i < lines.size() && lines.get(i).startsWith("|")) {
                    List<String> cells = new ArrayList<>();
                    for (String c : lines.get(i++).strip().replaceAll("^\\||\\|$", "").split("\\|")) cells.add(c.strip());
                    if (!cells.stream().allMatch(c -> c.matches("-+"))) rows.add(cells);
                }
                table(d, rows);
                continue;
            }
            boolean ordered = line.matches("^\\d+\\. .*");
            if (ordered || line.startsWith("- ")) {
                int n = 1;
                while (i < lines.size() && (ordered ? lines.get(i).matches("^\\d+\\. .*") : lines.get(i).startsWith("- "))) {
                    String item = lines.get(i++).replaceFirst(ordered ? "^\\d+\\. " : "^- ", "");
                    String marker = ordered ? (n++) + "." : "•";
                    d.need(16);
                    text(d, d.regular, 10.5f, MUTED, LEFT + 6, d.y, marker);
                    paragraph(d, item, LEFT + 22, RIGHT, 10.5f, 15);
                    d.y -= 2;
                }
                d.y -= 6;
                continue;
            }
            StringBuilder para = new StringBuilder();
            while (i < lines.size() && !lines.get(i).isBlank() && !lines.get(i).matches("^(#|>|\\||- |\\d+\\. |!\\[).*")) {
                para.append(lines.get(i++)).append(' ');
            }
            paragraph(d, para.toString().strip(), LEFT, RIGHT, 10.5f, 15);
            d.y -= 8;
        }
    }

    /** Word-wrapped text with **bold**, *italic* and `code` runs. Starts at d.y, leaves d.y below the last line. */
    private void paragraph(Doc d, String text, float x0, float x1, float size, float leading) throws IOException {
        List<Run> words = new ArrayList<>();
        Matcher m = Pattern.compile("\\*\\*([^*]+)\\*\\*|\\*([^*]+)\\*|`([^`]+)`|\\[([^\\]]+)]\\([^)]+\\)|([^*`\\[]+|[*`\\[])").matcher(text);
        while (m.find()) {
            PDFont f = m.group(1) != null ? d.bold : m.group(2) != null ? d.italic : m.group(3) != null ? d.mono : d.regular;
            String t = m.group(1) != null ? m.group(1) : m.group(2) != null ? m.group(2) : m.group(3) != null ? m.group(3)
                    : m.group(4) != null ? m.group(4) : m.group(5);
            for (String w : t.split("(?<= )")) if (!w.isEmpty()) words.add(new Run(w, f));
        }
        float x = x0;
        d.need(leading);
        for (Run r : words) {
            String w = safe(r.font(), r.text());
            float width = r.font().getStringWidth(w) / 1000 * size;
            if (x + width > x1 && x > x0 && !w.isBlank()) {
                d.y -= leading;
                d.need(leading);
                x = x0;
                w = w.stripLeading();
                width = r.font().getStringWidth(w) / 1000 * size;
            }
            text(d, r.font(), size, r.font() == d.mono ? ACCENT : INK, x, d.y, w);
            x += width;
        }
        d.y -= leading;
    }

    private void note(Doc d, String text) throws IOException {
        float size = 10f;
        int lines = Math.max(1, (int) Math.ceil(d.regular.getStringWidth(safe(d.regular, text)) / 1000 * size / (RIGHT - LEFT - 28)) + 1);
        float height = lines * 14 + 14;
        d.need(height + 8);
        d.cs.setNonStrokingColor(0.93f, 0.95f, 0.97f);
        d.cs.addRect(LEFT, d.y - height + 10, RIGHT - LEFT, height);
        d.cs.fill();
        d.cs.setNonStrokingColor(ACCENT[0], ACCENT[1], ACCENT[2]);
        d.cs.addRect(LEFT, d.y - height + 10, 3, height);
        d.cs.fill();
        d.y -= 4;
        paragraph(d, text, LEFT + 14, RIGHT - 12, size, 14);
        d.y -= 14;
    }

    private void table(Doc d, List<List<String>> rows) throws IOException {
        if (rows.isEmpty()) return;
        int cols = rows.getFirst().size();
        float[] weight = new float[cols];
        for (List<String> r : rows) for (int c = 0; c < cols && c < r.size(); c++) weight[c] = Math.max(weight[c], Math.min(60, r.get(c).length()) + 6);
        float sum = 0;
        for (float w : weight) sum += w;
        float[] width = new float[cols];
        for (int c = 0; c < cols; c++) width[c] = (RIGHT - LEFT) * weight[c] / sum;
        float size = 9f;
        for (int ri = 0; ri < rows.size(); ri++) {
            List<String> r = rows.get(ri);
            List<List<String>> wrapped = new ArrayList<>();
            int height = 1;
            for (int c = 0; c < cols; c++) {
                List<String> cell = wrap(ri == 0 ? d.bold : d.regular, c < r.size() ? strip(r.get(c)) : "", size, width[c] - 10);
                wrapped.add(cell);
                height = Math.max(height, cell.size());
            }
            float rowH = height * 12 + 8;
            d.need(rowH);
            if (ri == 0) {
                d.cs.setNonStrokingColor(0.90f, 0.93f, 0.96f);
                d.cs.addRect(LEFT, d.y - rowH + 10, RIGHT - LEFT, rowH);
                d.cs.fill();
            }
            float x = LEFT;
            for (int c = 0; c < cols; c++) {
                float ty = d.y;
                for (String l : wrapped.get(c)) {
                    text(d, ri == 0 ? d.bold : d.regular, size, INK, x + 5, ty, l);
                    ty -= 12;
                }
                x += width[c];
            }
            d.cs.setStrokingColor(0.80f, 0.83f, 0.87f);
            d.cs.setLineWidth(0.5f);
            d.cs.moveTo(LEFT, d.y - rowH + 10);
            d.cs.lineTo(RIGHT, d.y - rowH + 10);
            d.cs.stroke();
            d.y -= rowH;
        }
        d.y -= 10;
    }

    /** A screenshot: the top of the screen (where the action is), framed, with a numbered caption. */
    private void figure(Doc d, String caption, byte[] png) throws IOException {
        BufferedImage img = ImageIO.read(new ByteArrayInputStream(png));
        int cropH = Math.min(img.getHeight(), (int) (img.getWidth() * 0.62));
        BufferedImage top = img.getSubimage(0, 0, img.getWidth(), cropH);
        float w = RIGHT - LEFT;
        float h = w * cropH / img.getWidth();
        d.need(h + 34);
        PDImageXObject x = LosslessFactory.createFromImage(d.pdf, top);
        d.cs.drawImage(x, LEFT, d.y - h, w, h);
        d.cs.setStrokingColor(0.80f, 0.83f, 0.87f);
        d.cs.setLineWidth(0.6f);
        d.cs.addRect(LEFT, d.y - h, w, h);
        d.cs.stroke();
        d.y -= h + 14;
        text(d, d.italic, 9, MUTED, LEFT, d.y, "Figure " + (++d.figure) + ": " + caption);
        d.y -= 18;
    }

    // ---- cover, contents, header and footer, bookmarks -------------------------------------------------------

    private void cover(Doc d, PDPage page, String title, String id, String version) throws IOException {
        try (PDPageContentStream c = new PDPageContentStream(d.pdf, page)) {
            c.setNonStrokingColor(ACCENT[0], ACCENT[1], ACCENT[2]);
            c.addRect(0, H - 250, W, 250);
            c.fill();
            c.setNonStrokingColor(BRAND[0], BRAND[1], BRAND[2]);
            c.addRect(0, H - 256, W, 6);
            c.fill();
            white(c, d.bold, 11, LEFT, H - 90, "MINISTÉRIO DAS OBRAS PÚBLICAS  ·  TIMOR-LESTE");
            white(c, d.bold, 30, LEFT, H - 150, "e-Lisensa Konstrusaun");
            white(c, d.regular, 16, LEFT, H - 180, "User manual");
            text(c, d.bold, 24, INK, LEFT, H - 320, safe(d.bold, title));
            text(c, d.regular, 11, MUTED, LEFT, H - 345, "Construction licensing under Decree-Law 9/2022 and Law 1/2025");
            float y = H - 420;
            for (String[] row : new String[][] {{"Version", version + "  (English draft)"}, {"Document ID", id},
                    {"Status", "Draft for review: not an official MOP publication"}, {"Languages", "English now; Tetum and Portuguese to follow"}}) {
                text(c, d.regular, 10, MUTED, LEFT, y, row[0]);
                text(c, d.bold, 10, INK, LEFT + 110, y, row[1]);
                y -= 20;
            }
            c.setNonStrokingColor(0.80f, 0.10f, 0.10f);
            text(c, d.bold, 10, new float[] {0.75f, 0.12f, 0.12f}, LEFT, BOTTOM + 20,
                    "SPECIMEN  ·  ESPÉCIME  ·  ESPÉSIMEN — prototype documentation, no coat of arms or ministry logo");
        }
    }

    private void contents(Doc d, PDPage page, String title) throws IOException {
        try (PDPageContentStream c = new PDPageContentStream(d.pdf, page)) {
            text(c, d.bold, 18, ACCENT, LEFT, TOP, "Contents");
            float y = TOP - 36;
            for (Heading h : d.headings) {
                String n = String.valueOf(h.page() + 3); // cover and contents come first
                float nw = d.regular.getStringWidth(n) / 1000 * 11;
                String label = safe(d.regular, h.text());
                text(c, d.regular, 11, INK, LEFT, y, label);
                float lw = d.regular.getStringWidth(label) / 1000 * 11;
                StringBuilder dots = new StringBuilder();
                while (d.regular.getStringWidth(dots + " .") / 1000 * 11 < RIGHT - LEFT - lw - nw - 12) dots.append(" .");
                text(c, d.regular, 11, MUTED, LEFT + lw + 4, y, dots.toString());
                text(c, d.regular, 11, INK, RIGHT - nw, y, n);
                y -= 22;
            }
        }
    }

    private void chrome(Doc d, PDPage page, String title, String id, String version, int n, int total) throws IOException {
        try (PDPageContentStream c = new PDPageContentStream(d.pdf, page, PDPageContentStream.AppendMode.APPEND, true, true)) {
            text(c, d.regular, 8.5f, MUTED, LEFT, H - 48, "e-Lisensa Konstrusaun  ·  User manual  ·  " + safe(d.regular, title));
            text(c, d.bold, 8.5f, new float[] {0.75f, 0.12f, 0.12f}, RIGHT - d.bold.getStringWidth("SPECIMEN") / 1000 * 8.5f, H - 48, "SPECIMEN");
            c.setStrokingColor(0.80f, 0.83f, 0.87f);
            c.setLineWidth(0.5f);
            c.moveTo(LEFT, H - 56);
            c.lineTo(RIGHT, H - 56);
            c.moveTo(LEFT, 52);
            c.lineTo(RIGHT, 52);
            c.stroke();
            text(c, d.regular, 8.5f, MUTED, LEFT, 38, id + "  ·  " + version + "  ·  Draft for review");
            String p = "Page " + n + " of " + total;
            text(c, d.regular, 8.5f, MUTED, RIGHT - d.regular.getStringWidth(p) / 1000 * 8.5f, 38, p);
        }
    }

    private void outline(Doc d, PDPage cover, PDPage toc) {
        PDDocumentOutline outline = new PDDocumentOutline();
        outline.addLast(item("Cover", cover));
        outline.addLast(item("Contents", toc));
        for (Heading h : d.headings) outline.addLast(item(h.text(), d.content.get(h.page())));
        outline.openNode();
        d.pdf.getDocumentCatalog().setDocumentOutline(outline);
    }

    private static PDOutlineItem item(String title, PDPage page) {
        PDOutlineItem i = new PDOutlineItem();
        i.setTitle(title);
        PDPageFitWidthDestination dest = new PDPageFitWidthDestination();
        dest.setPage(page);
        i.setDestination(dest);
        return i;
    }

    // ---- helpers ----------------------------------------------------------------------------------------------

    private static void text(Doc d, PDFont f, float size, float[] rgb, float x, float y, String s) throws IOException {
        text(d.cs, f, size, rgb, x, y, safe(f, s));
    }

    private static void text(PDPageContentStream c, PDFont f, float size, float[] rgb, float x, float y, String s) throws IOException {
        c.beginText();
        c.setNonStrokingColor(rgb[0], rgb[1], rgb[2]);
        c.setFont(f, size);
        c.newLineAtOffset(x, y);
        c.showText(safe(f, s));
        c.endText();
    }

    private static void white(PDPageContentStream c, PDFont f, float size, float x, float y, String s) throws IOException {
        text(c, f, size, new float[] {1, 1, 1}, x, y, s);
    }

    private static List<String> wrap(PDFont f, String text, float size, float width) throws IOException {
        List<String> out = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String w : safe(f, text).split(" ")) {
            String candidate = line.isEmpty() ? w : line + " " + w;
            if (f.getStringWidth(candidate) / 1000 * size > width && !line.isEmpty()) {
                out.add(line.toString());
                line = new StringBuilder(w);
            } else {
                line = new StringBuilder(candidate);
            }
        }
        out.add(line.toString());
        return out;
    }

    private static String strip(String md) {
        return md.replaceAll("\\*\\*([^*]+)\\*\\*", "$1").replaceAll("\\*([^*]+)\\*", "$1").replaceAll("`([^`]+)`", "$1");
    }

    /** Keeps only what the standard PDF font can draw (e.g. arrows and "≤" become ASCII). */
    static String safe(PDFont f, String s) {
        String t = s.replace("→", "->").replace("←", "<-").replace("≤", "<=").replace("≥", ">=").replace(" ", " ");
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < t.length(); ) {
            int cp = t.codePointAt(i);
            String ch = new String(Character.toChars(cp));
            try {
                f.encode(ch);
                out.append(ch);
            } catch (IOException | IllegalArgumentException e) {
                out.append('?');
            }
            i += Character.charCount(cp);
        }
        return out.toString();
    }

    private static String fingerprint(String s) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(java.nio.charset.StandardCharsets.UTF_8)))
                    .substring(0, 8).toUpperCase(Locale.ROOT);
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
