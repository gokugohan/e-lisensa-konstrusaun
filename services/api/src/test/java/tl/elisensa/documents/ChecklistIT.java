package tl.elisensa.documents;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import tl.elisensa.applications.ApplicationDtos.CompletenessDecision;
import tl.elisensa.applications.ApplicationDtos.CreateApplication;
import tl.elisensa.applications.ApplicationDtos.PreliminaryDecision;
import tl.elisensa.applications.ApplicationService;
import tl.elisensa.applications.LicenceStageService;
import tl.elisensa.consultation.ConsultationBody;
import tl.elisensa.consultation.ConsultationService;
import tl.elisensa.security.Caller;
import tl.elisensa.shared.MissingDocumentsException;
import tl.elisensa.support.TestFiles;

/** Sprint 4b: required documents (DMN document-checklist; DL 9/2022 arts. 10(2), 11, 12, 17; R8). Docker required. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestFiles.class, tl.elisensa.support.Postgres.class})
class ChecklistIT {


    static final Caller ANA = Caller.applicant("sub-ana");
    static final Caller TINA = Caller.technician("sub-tina");

    @Autowired ApplicationService applications;
    @Autowired ChecklistService checklists;
    @Autowired DocumentService documents;
    @Autowired LicenceStageService stage;
    @Autowired ConsultationService consultations;
    @Autowired TestFiles.Docs docs;
    @Autowired MockMvc mvc;

    private static RequestPostProcessor login(String subject, String role) {
        return oidcLogin().idToken(t -> t.subject(subject)).authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    /** Two storeys: full regime (two stages). */
    private UUID fullDraft(String workType, boolean envRisk, boolean ownerIsApplicant, boolean landTitled) {
        return applications.createDraft(new CreateApplication("Ana Maria Ximenes", "BI-0061 4420", "DIL-CRR-04117",
                workType, "residential", 2, new BigDecimal("150"), new BigDecimal("40000"), null,
                true, false, false, envRisk, ownerIsApplicant, landTitled), ANA).id();
    }

    /** One storey, 80 m2, US$20,000, urban, no infrastructure or environmental risk: simplified regime (art. 11). */
    private UUID simplifiedDraft() {
        return applications.createDraft(new CreateApplication("Ana Maria Ximenes", "BI-0061 4420", "DIL-CRR-04117",
                "new", "residential", 1, new BigDecimal("80"), new BigDecimal("20000"), null,
                true, false, false, false), ANA).id();
    }

    private List<String> required(UUID id, int stageNo) {
        var a = applications.requireOwner(id, ANA);
        return checklists.checklist(a, applications.regimeOf(a)).stream()
                .filter(i -> i.stage() == stageNo).map(ChecklistService.Item::kind).toList();
    }

    @Test
    void art10_2_checklistFollowsTheRegimeTheWorksAndTheFacts() {
        UUID plain = fullDraft("extension", false, true, true);
        assertThat(required(plain, 1)).containsExactlyInAnyOrder(
                "landCert", "cadastralPlan", "idCard", "prelimDrawings", "description", "costEstimate", "designerDeclaration");
        assertThat(required(plain, 2)).containsExactlyInAnyOrder(
                "architecture", "structure", "water", "sewage", "electrical", "fire", "site", "directorDeclaration");

        // Not the owner, land not yet titled, demolition, environmental impact.
        UUID complex = fullDraft("demolition", true, false, false);
        assertThat(required(complex, 1))
                .contains("landSurvey", "ownerAuth", "demolitionPlan", "envLicence")
                .doesNotContain("landCert");

        // Art. 11: one stage only.
        UUID simple = simplifiedDraft();
        assertThat(applications.regimeOf(applications.requireOwner(simple, ANA))).isEqualTo("SIMPLIFIED");
        assertThat(required(simple, 1)).contains("structureSimple", "directorDeclaration");
        assertThat(required(simple, 2)).isEmpty();
    }

    @Test
    void art10_2_submissionIsRefusedWhileRequiredDocumentsAreMissing_andSaysWhich() throws Exception {
        UUID id = fullDraft("extension", false, true, true);
        documents.upload(id, "idCard", "bi.pdf", TestFiles.PDF, ANA);
        String body = "{\"applicantName\":\"x\",\"applicantIdNumber\":\"x\",\"parcelCadastralId\":\"DIL-CRR-04117\","
                + "\"workType\":\"extension\",\"buildingUse\":\"residential\",\"floors\":2,\"grossAreaM2\":150,"
                + "\"costUsd\":40000,\"urban\":true,\"riskZone\":false,\"externalInfra\":false,\"envRisk\":false}";

        mvc.perform(post("/api/applications/" + id + "/submit").with(login("sub-ana", "applicant")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("err.documentsMissing"))
                .andExpect(jsonPath("$.missing.length()").value(6))
                .andExpect(jsonPath("$.missing[?(@ == 'idCard')]").isEmpty())
                .andExpect(jsonPath("$.missing[?(@ == 'prelimDrawings')]").isNotEmpty());
        mvc.perform(get("/api/applications/" + id + "/checklist").with(login("sub-ana", "applicant")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.kind == 'idCard')].uploaded").value(true));

        docs.complete(id, ANA, 1);
        mvc.perform(post("/api/applications/" + id + "/submit").with(login("sub-ana", "applicant")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("SUBMITTED"));
    }

    @Test
    void art17_technicalDesignsNeedTheirDocuments() {
        UUID id = fullDraft("extension", false, true, true);
        docs.complete(id, ANA, 1);
        applications.submit(id, null, ANA);
        applications.decideCompleteness(id, new CompletenessDecision("COMPLETE", "OK"), TINA);
        applications.decidePreliminary(id, new PreliminaryDecision("APPROVE", "OK"), TINA);

        assertThatThrownBy(() -> stage.submitTechnicalDesigns(id, ANA))
                .isInstanceOfSatisfying(MissingDocumentsException.class,
                        e -> assertThat(e.missing()).contains("architecture", "structure", "fire"));
        docs.complete(id, ANA, 2);
        assertThat(stage.submitTechnicalDesigns(id, ANA).status().name()).isEqualTo("TECH_REVIEW");
    }

    @Test
    void art11_theSimplifiedRegimeTakesAllItsDocumentsWithTheApplication() {
        UUID id = simplifiedDraft();
        // directorDeclaration is a stage-2 document in the full regime, but stage 1 here.
        var d = documents.upload(id, "directorDeclaration", "dt.pdf", TestFiles.PDF, ANA);
        assertThat(d.stage()).isEqualTo(1);
        UUID full = fullDraft("extension", false, true, true);
        assertThatThrownBy(() -> documents.upload(full, "directorDeclaration", "dt.pdf", TestFiles.PDF, ANA))
                .isInstanceOf(IllegalStateException.class).hasMessage("err.documentNotNow");
    }

    @Test
    void art15_bodiesSeeTheTechnicalDocumentsButNeverIdentityOrOwnershipPapers() throws Exception {
        UUID id = fullDraft("extension", false, false, true); // with owner's authorisation
        docs.complete(id, ANA, 1);
        applications.submit(id, null, ANA);
        applications.decideCompleteness(id, new CompletenessDecision("COMPLETE", "OK"), TINA);
        consultations.send(id, Set.of(ConsultationBody.ANLA), TINA);
        String ref = applications.find(id, TINA).reference();
        UUID cid = consultations.forBody(Caller.body("sub-anla", "ANLA")).stream()
                .filter(c -> c.reference().equals(ref)).findFirst().orElseThrow().id();
        var anla = login("sub-anla", "body-anla");

        String json = mvc.perform(get("/api/body/consultations/" + cid + "/documents").with(anla))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(json).contains("prelimDrawings", "cadastralPlan", "description")
                .doesNotContain("idCard").doesNotContain("ownerAuth").doesNotContain("landCert");

        UUID idCard = documents.list(id, ANA).stream().filter(d -> d.kind().equals("idCard")).findFirst().orElseThrow().id();
        UUID drawings = documents.list(id, ANA).stream().filter(d -> d.kind().equals("prelimDrawings")).findFirst().orElseThrow().id();
        mvc.perform(get("/api/body/consultations/" + cid + "/documents/" + idCard + "/content").with(anla))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/body/consultations/" + cid + "/documents/" + drawings + "/content").with(anla))
                .andExpect(status().isOk());
        mvc.perform(get("/api/body/consultations/" + cid + "/documents").with(login("sub-fire", "body-fire")))
                .andExpect(status().isNotFound());
    }
}
