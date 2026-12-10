package tl.elisensa.help;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.NoSuchElementException;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Every role manual becomes a complete, print-quality PDF (owner's request). */
class HelpPdfTest {

    final HelpService help = new HelpService(new HelpPdf(Clock.fixed(Instant.parse("2026-11-19T00:00:00Z"), ZoneId.of("Asia/Dili"))));

    @ParameterizedTest
    @ValueSource(strings = {"applicant", "technician", "head", "director", "body", "legal-admin", "system-admin", "public"})
    void eachManualHasCoverContentsNumberedPagesBookmarksAndTheDraftMarking(String role) throws Exception {
        byte[] pdf = help.manualPdf(role);
        try (var doc = Loader.loadPDF(pdf)) {
            int pages = doc.getNumberOfPages();
            assertThat(pages).isGreaterThanOrEqualTo(3); // cover, contents, content
            String all = new PDFTextStripper().getText(doc);
            assertThat(all).contains("e-Lisensa Konstrusaun", "User manual", "Contents", "19 November 2026",
                    "MAN-" + role.toUpperCase(), "SPECIMEN", "Page 2 of " + pages, "Page " + pages + " of " + pages);
            assertThat(all).doesNotContain("**").doesNotContain("](img/"); // no raw Markdown left
            var outline = doc.getDocumentCatalog().getDocumentOutline();
            assertThat(outline).isNotNull();
            assertThat(outline.children().iterator().next().getTitle()).isEqualTo("Cover");
            assertThat(doc.getDocumentInformation().getTitle()).startsWith("e-Lisensa");
            // a look at the cover, the contents and the first content page (target/manuals, for review)
            Path dir = Files.createDirectories(Path.of("target", "manuals"));
            Files.write(dir.resolve(role + ".pdf"), pdf);
            var renderer = new PDFRenderer(doc);
            for (int p = 0; p < Math.min(3, pages); p++) {
                javax.imageio.ImageIO.write(renderer.renderImageWithDPI(p, 60), "png", dir.resolve(role + "-p" + (p + 1) + ".png").toFile());
            }
        }
    }

    @Test
    void theApplicantManualCarriesItsScreenshotsAsFigures() throws Exception {
        try (var doc = Loader.loadPDF(help.manualPdf("applicant"))) {
            int images = 0;
            for (var page : doc.getPages()) {
                for (var name : page.getResources().getXObjectNames()) {
                    if (page.getResources().getXObject(name) instanceof PDImageXObject) images++;
                }
            }
            assertThat(images).isGreaterThanOrEqualTo(6);
            assertThat(new PDFTextStripper().getText(doc)).contains("Figure 1: The application form");
        }
    }

    @Test
    void unknownManualsAndImagePathTricksAreRefused() {
        assertThatThrownBy(() -> help.manual("root")).isInstanceOf(NoSuchElementException.class);
        assertThatThrownBy(() -> help.image("../application.yml")).isInstanceOf(NoSuchElementException.class);
    }
}
