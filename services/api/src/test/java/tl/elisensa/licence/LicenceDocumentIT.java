package tl.elisensa.licence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.UUID;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import tl.elisensa.applications.ApplicationDtos.CompletenessDecision;
import tl.elisensa.applications.ApplicationDtos.CreateApplication;
import tl.elisensa.applications.ApplicationDtos.LicenceDecision;
import tl.elisensa.applications.ApplicationDtos.PreliminaryDecision;
import tl.elisensa.applications.ApplicationService;
import tl.elisensa.applications.LicenceStageService;
import tl.elisensa.fees.FeeService;
import tl.elisensa.security.Caller;
import tl.elisensa.support.TestFiles;

/** Sprint 5b: licence document (art. 26) and site notice (art. 27) as PDF; public check (R11). Docker required. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestFiles.class, tl.elisensa.support.Postgres.class})
class LicenceDocumentIT {


    static final Caller ANA = Caller.applicant("sub-ana");
    static final Caller TINA = Caller.technician("sub-tina");
    static final Caller DG = Caller.director("sub-dg");

    @Autowired ApplicationService applications;
    @Autowired LicenceStageService stage;
    @Autowired FeeService fees;
    @Autowired TestFiles.Docs docs;
    @Autowired MockMvc mvc;

    private static RequestPostProcessor login(String subject, String role) {
        return oidcLogin().idToken(t -> t.subject(subject)).authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    private UUID draft() {
        return applications.createDraft(new CreateApplication("Ana Maria Ximenes", "BI-0061 4420", "DIL-CRR-04117",
                "extension", "residential", 2, new BigDecimal("150"), new BigDecimal("40000"), null,
                true, false, false, false), ANA).id();
    }

    /** All the way to an issued licence (arts. 10-26). */
    private UUID issued() {
        UUID id = draft();
        docs.complete(id, ANA, 1);
        applications.submit(id, null, ANA);
        applications.decideCompleteness(id, new CompletenessDecision("COMPLETE", "OK"), TINA);
        applications.decidePreliminary(id, new PreliminaryDecision("APPROVE", "OK"), TINA);
        docs.complete(id, ANA, 2);
        stage.submitTechnicalDesigns(id, ANA);
        stage.proposeLicence(id, new LicenceDecision("APPROVE", "OK"), TINA);
        stage.decideLicence(id, new LicenceDecision("APPROVE", "Keep a 3 m setback from the road"), DG);
        docs.complete(id, ANA, 3);
        fees.declarePaid(id, ANA);
        fees.decidePayment(id, true, null, TINA);
        stage.issueLicence(id, TINA);
        return id;
    }

    private static String text(byte[] pdf) throws Exception {
        try (var doc = Loader.loadPDF(pdf)) {
            return new PDFTextStripper().getText(doc);
        }
    }

    @Test
    void r11_theQrCodeOnTheLicenceOpensThePublicCheckOfThatLicence() throws Exception {
        UUID id = issued();
        String number = applications.find(id, ANA).licenceNumber();
        byte[] pdf = mvc.perform(get("/api/applications/" + id + "/licence.pdf").with(login("sub-ana", "applicant")))
                .andReturn().getResponse().getContentAsByteArray();
        java.awt.image.BufferedImage page;
        try (var doc = Loader.loadPDF(pdf)) {
            page = new org.apache.pdfbox.rendering.PDFRenderer(doc).renderImageWithDPI(0, 150);
        }
        int[] pixels = page.getRGB(0, 0, page.getWidth(), page.getHeight(), null, 0, page.getWidth());
        var bitmap = new com.google.zxing.BinaryBitmap(new com.google.zxing.common.HybridBinarizer(
                new com.google.zxing.RGBLuminanceSource(page.getWidth(), page.getHeight(), pixels)));
        String decoded = new com.google.zxing.qrcode.QRCodeReader().decode(bitmap,
                java.util.Map.of(com.google.zxing.DecodeHintType.TRY_HARDER, Boolean.TRUE)).getText();
        assertThat(decoded).isEqualTo("http://localhost:5173/verify/" + number);
    }

    @Test
    void art26_licenceDocumentIsBilingual_markedSpecimen_withConditionsAndTheCheckLink() throws Exception {
        UUID id = issued();
        String number = applications.find(id, ANA).licenceNumber();

        byte[] pdf = mvc.perform(get("/api/applications/" + id + "/licence.pdf").with(login("sub-ana", "applicant")))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/pdf"))
                .andReturn().getResponse().getContentAsByteArray();

        assertThat(new String(pdf, 0, 5)).isEqualTo("%PDF-");
        String t = text(pdf);
        assertThat(t).contains("LISENSA KONSTRUSAUN", "LICENÇA DE CONSTRUÇÃO", number, "Ana Maria Ximenes",
                "DIL-CRR-04117", "Keep a 3 m setback from the road", "art. 26.º", "ESPÉCIME", "/verify/" + number);
        assertThat(t.replaceAll("\\s", "")).contains("SPECIMEN"); // the diagonal watermark (extracted in pieces)
        assertThat(t.indexOf("LISENSA KONSTRUSAUN")).isLessThan(t.indexOf("LICENÇA DE CONSTRUÇÃO")); // Tetum first
    }

    @Autowired IssuedDocumentRepository archive;

    @Test
    void art26_27_issuedDocumentsAreArchivedOnceAtIssue_andEveryDownloadIsTheSameBytes() throws Exception {
        UUID id = issued();
        // archived in the issuing transaction, before anyone downloads (licence and site notice)
        String hash = archive.findByApplicationIdAndKind(id, LicenceDocumentService.Kind.LICENCE).orElseThrow().getSha256();
        assertThat(archive.findByApplicationIdAndKind(id, LicenceDocumentService.Kind.SITE_NOTICE)).isPresent();

        var first = mvc.perform(get("/api/applications/" + id + "/licence.pdf").with(login("sub-ana", "applicant")))
                .andExpect(status().isOk()).andExpect(header().string("X-Document-SHA256", hash))
                .andReturn().getResponse().getContentAsByteArray();
        var second = mvc.perform(get("/api/applications/" + id + "/licence.pdf").with(login("sub-tina", "mop-technician")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        assertThat(second).isEqualTo(first);
        assertThat(LicenceDocumentService.sha256(first)).isEqualTo(hash);

        // anyone can check a copy against the original (R11)
        String number = applications.find(id, ANA).licenceNumber();
        mvc.perform(get("/api/public/licences/" + number))
                .andExpect(jsonPath("$.licenceSha256").value(hash))
                .andExpect(jsonPath("$.useLicenceSha256").doesNotExist());
    }

    @Test
    void art27_siteNoticeShowsInitialsOnly() throws Exception {
        UUID id = issued();
        byte[] pdf = mvc.perform(get("/api/applications/" + id + "/site-notice.pdf").with(login("sub-ana", "applicant")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        String t = text(pdf);
        assertThat(t).contains("AVIZU OBRA", "AVISO DE OBRA", "A. M. X.", "art. 27.º", "ESPÉCIME")
                .doesNotContain("Ana Maria Ximenes");
        assertThat(t.replaceAll("\\s", "")).contains("SPECIMEN");
    }

    @Test
    void r11_anyoneCanCheckALicenceByNumber_andSeesNoNames() throws Exception {
        UUID id = issued();
        String number = applications.find(id, ANA).licenceNumber();
        mvc.perform(get("/api/public/licences/" + number)) // no login
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("VALID"))
                .andExpect(jsonPath("$.holderInitials").value("A. M. X."))
                .andExpect(jsonPath("$.parcelCadastralId").value("DIL-CRR-04117"))
                .andExpect(jsonPath("$.applicantName").doesNotExist());
        mvc.perform(get("/api/public/licences/LIC-1999-9999")).andExpect(status().isNotFound());
    }

    @Test
    void noLicenceDocumentBeforeIssue_andNoneForOthers() throws Exception {
        UUID id = draft();
        mvc.perform(get("/api/applications/" + id + "/licence.pdf").with(login("sub-ana", "applicant")))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.detail").value("err.noLicence"));
        UUID done = issued();
        mvc.perform(get("/api/applications/" + done + "/licence.pdf").with(login("sub-bruno", "applicant")))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/applications/" + done + "/licence.pdf").with(login("sub-tina", "mop-technician")))
                .andExpect(status().isOk());
    }

    @Test
    void initialsKeepOnlyFirstLetters() {
        assertThat(LicenceDocumentService.initials("ana maria ximenes")).isEqualTo("A. M. X.");
        assertThat(LicenceDocumentService.initials("  Élia  da Costa ")).isEqualTo("É. D. C.");
    }
}
