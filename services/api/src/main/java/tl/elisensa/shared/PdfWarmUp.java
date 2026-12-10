package tl.elisensa.shared;

import java.io.OutputStream;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * PDFBox builds its font cache the first time it draws text (several seconds). Official PDFs are made inside the
 * issuing transaction (ADR 0015), so the first licence issued would wait for it: do it once in the background at start.
 */
@Component
class PdfWarmUp {

    private static final Logger log = LoggerFactory.getLogger(PdfWarmUp.class);

    @EventListener(ApplicationReadyEvent.class)
    void warmUp() {
        Thread t = new Thread(() -> {
            long start = System.nanoTime();
            try (PDDocument doc = new PDDocument()) {
                PDPage page = new PDPage();
                doc.addPage(page);
                try (PDPageContentStream c = new PDPageContentStream(doc, page)) {
                    PdfKit.watermark(c, new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD), 600, 800);
                    new PdfKit.Writer(c, 50, 700).line(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 10, "Lisensa / Licença");
                    PdfKit.qr(c, "warm-up", 50, 50, 100);
                }
                doc.save(OutputStream.nullOutputStream());
                log.info("PDF engine ready in {} ms", (System.nanoTime() - start) / 1_000_000);
            } catch (Exception e) {
                log.warn("PDF warm-up failed: {}", e.getClass().getSimpleName());
            }
        }, "pdf-warm-up");
        t.setDaemon(true);
        t.start();
    }
}
