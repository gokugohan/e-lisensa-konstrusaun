package tl.elisensa.security;

import org.springframework.context.annotation.Import;
import tl.elisensa.support.TestFiles;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import tl.elisensa.applications.ApplicationDtos.CreateApplication;
import tl.elisensa.applications.ApplicationService;

/**
 * Sprint 1 access rules, enforced by the server (project rule 1): who may call what, and an applicant
 * sees only their own applications. A stranger's application looks like one that does not exist.
 */
@SpringBootTest
@Import({TestFiles.class, tl.elisensa.support.Postgres.class})
@AutoConfigureMockMvc
class AccessRulesIT {


    @Autowired MockMvc mvc;
    @Autowired ApplicationService service;
    @Autowired TestFiles.Docs docs;
    @Autowired tl.elisensa.audit.AuditService audit;

    private static RequestPostProcessor login(String subject, String role) {
        return oidcLogin()
                .idToken(t -> t.subject(subject))
                .authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    private static final RequestPostProcessor ANA = login("sub-ana", Caller.APPLICANT);
    private static final RequestPostProcessor BRUNO = login("sub-bruno", Caller.APPLICANT);
    private static final RequestPostProcessor TINA = login("sub-tina", Caller.TECHNICIAN);

    private java.util.UUID anasApplication() {
        return service.createDraft(new CreateApplication("Ana Maria Ximenes", "BI-0061 4420", "DIL-CRR-04117",
                "extension", "residential", 2, new BigDecimal("150"), new BigDecimal("40000"), null,
                true, false, false, false), Caller.applicant("sub-ana")).id();
    }

    @Test
    void aBadRequestStaysA400_andIsNotHiddenBehindA403() throws Exception {
        // Regression: the error dispatch to /error used to be denied, so every validation error became 403.
        mvc.perform(post("/api/applications").with(ANA).with(csrf())
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("err.badRequest")); // required numbers missing: unreadable
        // translated per field, never echoing the values sent
        mvc.perform(post("/api/applications").with(ANA).with(csrf())
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"applicantName\":\" \",\"applicantIdNumber\":\"BI-1\",\"parcelCadastralId\":\"DIL-CRR-04117\","
                                + "\"workType\":\"new\",\"buildingUse\":\"residential\",\"floors\":1,\"grossAreaM2\":80,\"costUsd\":1,"
                                + "\"urban\":true,\"riskZone\":false,\"externalInfra\":false,\"envRisk\":false}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("err.validation"))
                .andExpect(jsonPath("$.fields.applicantName").value("val.required"));
        mvc.perform(post("/api/applications").with(ANA).with(csrf())
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"applicantName\":\"Ana\",\"applicantIdNumber\":\"BI-1\",\"parcelCadastralId\":\"nope\","
                                + "\"workType\":\"new\",\"buildingUse\":\"residential\",\"floors\":1,\"grossAreaM2\":80,\"costUsd\":1,"
                                + "\"urban\":true,\"riskZone\":false,\"externalInfra\":false,\"envRisk\":false}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.parcelCadastralId").value("val.format"));
        mvc.perform(post("/api/applications").with(ANA).with(csrf())
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON).content("{not json"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.detail").value("err.badRequest"));
    }

    @Test
    void anonymousApiCallGets401NotARedirect() throws Exception {
        mvc.perform(get("/api/officer/queue")).andExpect(status().isUnauthorized());
        // "Who am I" answers a visitor with 204 (nobody), not 401: no failed request logged on public pages.
        mvc.perform(get("/api/me")).andExpect(status().isNoContent());
    }

    @Test
    void eligibilityCheckIsPublic() throws Exception {
        mvc.perform(post("/api/eligibility").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"workType":"new","riskZone":false,"publicEntity":false,"urban":true,
                                 "traditionalSingleFamily":false,"costUsd":20000,"externalInfra":false,
                                 "floors":1,"envRisk":false,"areaM2":80}"""))
                .andExpect(status().isOk());
    }

    @Test
    void onlyTechniciansReachTheOfficerQueue() throws Exception {
        mvc.perform(get("/api/officer/queue").with(ANA)).andExpect(status().isForbidden());
        mvc.perform(get("/api/officer/queue").with(TINA)).andExpect(status().isOk());
    }

    @Test
    void applicantSeesOnlyOwnApplication() throws Exception {
        String id = anasApplication().toString();
        mvc.perform(get("/api/applications/" + id).with(ANA))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id));
        mvc.perform(get("/api/applications/" + id).with(TINA)).andExpect(status().isOk());
        mvc.perform(get("/api/applications/" + id).with(BRUNO)).andExpect(status().isNotFound());
    }

    @Test
    void myApplicationsListsOnlyTheCallersOwn() throws Exception {
        RequestPostProcessor carla = login("sub-carla", Caller.APPLICANT);
        String first = service.createDraft(new CreateApplication("Carla Soares", "BI-0070 1111", "DIL-CRR-04120",
                "new", "residential", 1, new BigDecimal("80"), new BigDecimal("15000"), null,
                true, false, false, false), Caller.applicant("sub-carla")).id().toString();
        anasApplication(); // someone else's
        mvc.perform(get("/api/applications").with(carla))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(first))
                .andExpect(jsonPath("$[0].status").value("DRAFT"));
        mvc.perform(get("/api/applications")).andExpect(status().isUnauthorized());
    }

    @Test
    void applicantCannotActOnSomeoneElsesApplicationOrAsStaff() throws Exception {
        String id = anasApplication().toString();
        mvc.perform(post("/api/applications/" + id + "/corrections").with(BRUNO).with(csrf()))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/officer/applications/" + id + "/completeness").with(ANA).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"outcome\":\"COMPLETE\",\"note\":\"x\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void stateChangingCallsNeedACsrfToken() throws Exception {
        mvc.perform(post("/api/applications/" + anasApplication() + "/corrections").with(ANA))
                .andExpect(status().isForbidden());
    }

    @Test
    void auditTrailRecordsWhoActedButTheTimelineDoesNotShowIt() throws Exception {
        String facts = """
                {"applicantName":"Ana Maria Ximenes","applicantIdNumber":"BI-0061 4420","parcelCadastralId":"DIL-CRR-04117",
                 "workType":"extension","buildingUse":"residential","floors":2,"grossAreaM2":150,"costUsd":40000,
                 "urban":true,"riskZone":false,"externalInfra":false,"envRisk":false}""";
        java.util.UUID id = anasApplication();
        docs.complete(id, Caller.applicant("sub-ana"), 1);
        mvc.perform(post("/api/applications/" + id + "/submit").with(ANA).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(facts)).andExpect(status().isOk());
        String json = mvc.perform(post("/api/officer/applications/" + id + "/completeness").with(TINA).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"outcome\":\"CORRECTIONS\",\"note\":\"Planta em falta\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        var subjects = audit.timeline(id).stream()
                .collect(java.util.stream.Collectors.toMap(e -> e.getEventKey(), e -> String.valueOf(e.getActorSubject()),
                        (first, later) -> first)); // several ev.documentUploaded
        org.assertj.core.api.Assertions.assertThat(subjects)
                .containsEntry("ev.submitted", "sub-ana")
                .containsEntry("ev.itemsRequested", "sub-tina");
        org.assertj.core.api.Assertions.assertThat(json).doesNotContain("sub-ana").doesNotContain("sub-tina");
    }

    @Test
    void meShowsRolesFromTheSession() throws Exception {
        mvc.perform(get("/api/me").with(TINA))
                .andExpect(status().isOk()).andExpect(jsonPath("$.roles[0]").value("mop-technician"));
    }
}
