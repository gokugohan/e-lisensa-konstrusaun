package tl.elisensa.documents;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.MountableFile;
import tl.elisensa.applications.ApplicationDtos.CreateApplication;
import tl.elisensa.applications.ApplicationService;
import tl.elisensa.security.Caller;

/**
 * Sprint 4: documents (DL 9/2022 arts. 10(2), 17) against real PostgreSQL and real SeaweedFS (Docker required).
 * The virus scanner here is a stand-in that recognises the EICAR test file; the real clamd protocol is covered by
 * ClamdScannerTest and was checked by hand against ClamAV.
 */
@SpringBootTest
@Import(tl.elisensa.support.Postgres.class)
@AutoConfigureMockMvc
@Testcontainers
class DocumentsIT {


    /** The document store exactly as in infra/docker-compose.yml: same image, same options, same key file. */
    @Container
    static GenericContainer<?> store = new GenericContainer<>(DockerImageName.parse("chrislusf/seaweedfs:4.56"))
            .withCopyFileToContainer(MountableFile.forHostPath("../../infra/seaweedfs/s3.json"), "/etc/seaweedfs/s3.json")
            .withCommand("server", "-dir=/data", "-ip=127.0.0.1", "-ip.bind=127.0.0.1", "-volume.max=0",
                    "-master.volumeSizeLimitMB=1024", "-s3", "-s3.ip.bind=0.0.0.0", "-s3.port=8333",
                    "-s3.config=/etc/seaweedfs/s3.json")
            .withExposedPorts(8333, 8888, 9333)
            .waitingFor(Wait.forHttp("/healthz").forPort(8333));

    private static String url(int port) {
        return "http://" + store.getHost() + ":" + store.getMappedPort(port);
    }

    @DynamicPropertySource
    static void storage(DynamicPropertyRegistry r) {
        r.add("elisensa.files.s3.endpoint", () -> url(8333));
        r.add("elisensa.files.s3.access-key", () -> "elisensa");
        r.add("elisensa.files.s3.secret-key", () -> "elisensa-dev-only");
        r.add("elisensa.files.max-bytes", () -> "2048");
    }

    /**
     * Someone opens System status on a new installation, before the first upload: the bucket is asked for and does not
     * exist yet. SeaweedFS 3.97 remembered that answer and every later read failed, so all tests here run after it.
     */
    @org.junit.jupiter.api.BeforeAll
    static void theBucketIsAskedForBeforeItExists() throws Exception {
        var client = io.minio.MinioClient.builder().endpoint(url(8333)).credentials("elisensa", "elisensa-dev-only").build();
        assertThat(client.bucketExists(io.minio.BucketExistsArgs.builder().bucket("elisensa-documents").build())).isFalse();
    }

    static final String EICAR = "X5O!P%@AP[4\\PZX54(P^)7CC)7}$EICAR-STANDARD-ANTIVIRUS-TEST-FILE!$H+H*";

    @TestConfiguration
    static class Scanner {
        @Bean @Primary VirusScanner eicarOnly() {
            return content -> new String(content, StandardCharsets.ISO_8859_1).contains("EICAR-STANDARD-ANTIVIRUS-TEST-FILE")
                    ? "Eicar-Test-Signature" : null;
        }
    }

    @Autowired MockMvc mvc;
    @Autowired ApplicationService applications;
    @Autowired DocumentRepository documents;
    @Autowired DocumentStore files;

    /**
     * The store is never open to the public (docs/security.md, A01): its S3 port refuses anyone without the key, and
     * the ports that have no login (filer, master) cannot be reached from outside the container.
     */
    @Test
    void owaspA01_theStoreRefusesAnyoneWithoutTheKey_andItsInternalPortsAreClosed() throws Exception {
        files.put("check/secret-plan", "private".getBytes(StandardCharsets.UTF_8), "text/plain");
        try (var in = files.get("check/secret-plan")) { // the API, with the key, reads it
            assertThat(new String(in.readAllBytes(), StandardCharsets.UTF_8)).isEqualTo("private");
        }
        try (var http = java.net.http.HttpClient.newHttpClient()) {
            for (String path : java.util.List.of("/", "/elisensa-documents", "/elisensa-documents/check/secret-plan")) {
                var r = http.send(java.net.http.HttpRequest.newBuilder(java.net.URI.create(url(8333) + path)).build(),
                        java.net.http.HttpResponse.BodyHandlers.ofString());
                assertThat(r.statusCode()).as(path).isEqualTo(403);
                assertThat(r.body()).as(path).doesNotContain("private").doesNotContain("<Contents>");
            }
            for (int port : new int[] {8888, 9333}) {
                var request = java.net.http.HttpRequest.newBuilder(java.net.URI.create(url(port) + "/")).build();
                org.assertj.core.api.Assertions.assertThatThrownBy(
                        () -> http.send(request, java.net.http.HttpResponse.BodyHandlers.ofString())).isInstanceOf(java.io.IOException.class);
            }
        }
        files.delete("check/secret-plan");
    }

    private static RequestPostProcessor login(String subject, String role) {
        return oidcLogin().idToken(t -> t.subject(subject)).authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    static final RequestPostProcessor ANA = login("sub-ana", "applicant");
    static final RequestPostProcessor BRUNO = login("sub-bruno", "applicant");
    static final RequestPostProcessor TINA = login("sub-tina", "mop-technician");
    static final RequestPostProcessor ANLA = login("sub-anla", "body-anla");
    static final byte[] PDF = "%PDF-1.7\n1 0 obj << >> endobj\n%%EOF".getBytes(StandardCharsets.US_ASCII);

    private UUID draft() {
        return applications.createDraft(new CreateApplication("Ana Maria Ximenes", "BI-0061 4420", "DIL-CRR-04117",
                "extension", "residential", 2, new BigDecimal("150"), new BigDecimal("40000"), null,
                true, false, false, false), Caller.applicant("sub-ana")).id();
    }

    private static MockMultipartFile file(String name, byte[] bytes) {
        return new MockMultipartFile("file", name, "application/pdf", bytes);
    }

    @Test
    void art10_applicantUploadsAStage1Document_andStaffCanDownloadTheSameBytes() throws Exception {
        UUID id = draft();
        String json = mvc.perform(multipart("/api/applications/" + id + "/documents")
                        .file(file("C:\\fakepath\\Planta kadastrál.pdf", PDF)).param("kind", "cadastralPlan").with(ANA).with(csrf()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.stage").value(1))
                .andExpect(jsonPath("$.fileName").value("Planta kadastrál.pdf"))
                .andExpect(jsonPath("$.contentType").value("application/pdf"))
                .andReturn().getResponse().getContentAsString();
        String docId = com.jayway.jsonpath.JsonPath.read(json, "$.id");

        mvc.perform(get("/api/applications/" + id + "/documents").with(TINA))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].kind").value("cadastralPlan"));
        mvc.perform(get("/api/applications/" + id + "/documents/" + docId + "/content").with(TINA))
                .andExpect(status().isOk())
                .andExpect(content().bytes(PDF))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Cache-Control", "no-store"));
        // The object key in storage carries no personal data.
        var stored = documents.findById(UUID.fromString(docId)).orElseThrow();
        assertThat(stored.getObjectKey()).startsWith(id + "/").doesNotContain("Planta").doesNotContain("Ana");
    }

    @Test
    void art10_aWrongUploadCanBeRemovedWhileTheStageIsOpen_andIsKeptInTheAuditTrail() throws Exception {
        UUID id = draft();
        String json = mvc.perform(multipart("/api/applications/" + id + "/documents")
                        .file(file("wrong.pdf", PDF)).param("kind", "cadastralPlan").with(ANA).with(csrf()))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String docId = com.jayway.jsonpath.JsonPath.read(json, "$.id");

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .delete("/api/applications/" + id + "/documents/" + docId).with(TINA).with(csrf()))
                .andExpect(status().isNotFound()); // only the applicant removes their own uploads
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .delete("/api/applications/" + id + "/documents/" + docId).with(ANA).with(csrf()))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/applications/" + id + "/documents").with(ANA)).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/applications/" + id + "/documents/" + docId + "/content").with(ANA)).andExpect(status().isNotFound());
        assertThat(documents.findById(UUID.fromString(docId)).orElseThrow()).isNotNull(); // kept for the audit trail
        mvc.perform(get("/api/applications/" + id).with(ANA))
                .andExpect(jsonPath("$.timeline[?(@.eventKey == 'ev.documentRemoved')].note").value("cadastralPlan"));
    }

    @Test
    void othersCannotSeeOrAddDocuments() throws Exception {
        UUID id = draft();
        mvc.perform(multipart("/api/applications/" + id + "/documents").file(file("a.pdf", PDF))
                .param("kind", "idCard").with(BRUNO).with(csrf())).andExpect(status().isNotFound());
        mvc.perform(multipart("/api/applications/" + id + "/documents").file(file("a.pdf", PDF))
                .param("kind", "idCard").with(TINA).with(csrf())).andExpect(status().isNotFound()); // staff do not upload for the applicant
        mvc.perform(get("/api/applications/" + id + "/documents").with(BRUNO)).andExpect(status().isNotFound());
        mvc.perform(get("/api/applications/" + id + "/documents").with(ANLA)).andExpect(status().isForbidden());
        mvc.perform(multipart("/api/applications/" + id + "/documents").file(file("a.pdf", PDF))
                .param("kind", "idCard").with(ANA)).andExpect(status().isForbidden()); // no CSRF token
    }

    @Test
    void filesAreCheckedBeforeTheyAreKept() throws Exception {
        UUID id = draft();
        java.util.function.Function<MockMultipartFile, org.springframework.test.web.servlet.RequestBuilder> up =
                f -> multipart("/api/applications/" + id + "/documents").file(f).param("kind", "idCard").with(ANA).with(csrf());

        // A virus (EICAR test file, even disguised with a PDF header) is refused and never stored.
        mvc.perform(up.apply(file("scan.pdf", ("%PDF-1.4\n" + EICAR).getBytes(StandardCharsets.US_ASCII))))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.detail").value("err.fileInfected"));
        // Scanned before the type check: a threat of any type is reported as a threat.
        mvc.perform(up.apply(file("readme.pdf", EICAR.getBytes(StandardCharsets.US_ASCII))))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.detail").value("err.fileInfected"));
        // A program renamed to .pdf is refused: the type comes from the bytes.
        mvc.perform(up.apply(file("plan.pdf", new byte[] {'M', 'Z', (byte) 0x90, 0, 3, 0})))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.detail").value("err.fileType"));
        mvc.perform(up.apply(file("empty.pdf", new byte[0])))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.detail").value("err.fileEmpty"));
        byte[] big = new byte[4096];
        System.arraycopy(PDF, 0, big, 0, PDF.length);
        mvc.perform(up.apply(file("big.pdf", big))) // limit set to 2 KB for this test
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.detail").value("err.fileTooLarge"));
        mvc.perform(multipart("/api/applications/" + id + "/documents").file(file("a.pdf", PDF))
                        .param("kind", "notAKind").with(ANA).with(csrf()))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.detail").value("err.documentKind"));

        assertThat(documents.findByApplicationIdAndRemovedOnIsNullOrderByStageAscKindAscUploadedOnAsc(id)).isEmpty();
    }

    @Test
    void art17_technicalDesignDocumentsWaitForThePreliminaryApproval() throws Exception {
        UUID id = draft();
        mvc.perform(multipart("/api/applications/" + id + "/documents").file(file("arq.pdf", PDF))
                        .param("kind", "architecture").with(ANA).with(csrf()))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.detail").value("err.documentNotNow"));
    }
}
