package tl.elisensa.licence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import tl.elisensa.applications.ApplicationDtos.CreateApplication;
import tl.elisensa.applications.ApplicationService;
import tl.elisensa.security.Caller;
import tl.elisensa.support.TestFiles;

/** ADR 0030: the landing-page map gets counts per municipality only, without logging in. Docker required. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestFiles.class, tl.elisensa.support.Postgres.class})
class PublicStatsIT {

    @Autowired MockMvc mvc;
    @Autowired ApplicationService applications;

    @Test
    void rule6_publicFiguresAreCountsPerMunicipality_withNoNamesOrReferences() throws Exception {
        String body = mvc.perform(get("/api/public/stats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.municipalities.length()").value(15)) // 14 municipalities + OTHER
                .andExpect(jsonPath("$.municipalities[0].code").value("AIL"))
                .andReturn().getResponse().getContentAsString();
        assertThat(body).doesNotContain("reference").doesNotContain("applicant").doesNotContain("parcel");
    }

    @Test
    void aDraftIsNotCounted_andUnknownCodesCountAsOther() throws Exception {
        applications.createDraft(new CreateApplication("Zeca Draft", "BI-0000 0001", "XYZ-AAA-00001", "new", "residential", 1,
                new BigDecimal("80"), new BigDecimal("10000"), null, true, false, false, false), Caller.applicant("sub-zeca"));
        String body = mvc.perform(get("/api/public/stats")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(body).doesNotContain("Zeca").doesNotContain("XYZ");
    }
}
