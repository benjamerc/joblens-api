package com.joblens.cv;

import com.jayway.jsonpath.JsonPath;
import com.joblens.cv.api.CvApi;
import com.joblens.cv.infrastructure.storage.StorageProperties;
import com.joblens.support.DatabaseCleaner;
import com.joblens.support.FlowIntegrationTest;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.FileSystemUtils;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Not @Transactional on purpose: every request commits, so the FK order on account deletion
 * and the file deletion after commit are observed as they would be in production.
 */
@FlowIntegrationTest
class CvFlowIntegrationTest {

    private static final String EMAIL = "cv-flow@example.com";
    private static final String OTHER_EMAIL = "cv-flow-other@example.com";
    private static final String PASSWORD = "secret-password";
    private static final String FILE_NAME = "cv.pdf";
    private static final String TEXT = "Jane Doe";
    private static final byte[] PDF = pdf(TEXT);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private CvApi cvApi;

    @Autowired
    private StorageProperties storageProperties;

    @Autowired
    private DatabaseCleaner databaseCleaner;

    @BeforeEach
    @AfterEach
    void cleanDatabaseAndStorage() throws IOException {
        databaseCleaner.clean();
        // Removes the folder too, so nothing is left in the temp directory; storing a file creates it again.
        FileSystemUtils.deleteRecursively(storageProperties.basePath());
    }

    @Test
    void uploadListAndDownload_validPdf_storesRowAndFileAndReturnsSameBytes() throws Exception {
        String token = bearer(registerAndLogin(EMAIL));

        MvcResult uploadResult = upload(token)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.fileName").value(FILE_NAME))
                .andReturn();
        String publicId = publicIdFrom(uploadResult);

        assertThat(jdbcTemplate.queryForObject(
                "select content from cv where public_id = ?::uuid", String.class, publicId)).isEqualTo(TEXT);
        String storageKey = jdbcTemplate.queryForObject(
                "select storage_key from cv where public_id = ?::uuid", String.class, publicId);
        assertThat(storageProperties.basePath().resolve(storageKey)).hasBinaryContent(PDF);

        mockMvc.perform(get("/cvs").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].publicId").value(publicId))
                .andExpect(jsonPath("$[0].fileName").value(FILE_NAME));
        mockMvc.perform(get("/cvs/{publicId}", publicId).header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(content().bytes(PDF));
    }

    @Test
    void getFile_otherUsersCv_returns404() throws Exception {
        String ownerToken = bearer(registerAndLogin(EMAIL));
        String otherToken = bearer(registerAndLogin(OTHER_EMAIL));
        String publicId = publicIdFrom(upload(ownerToken).andExpect(status().isCreated()).andReturn());

        mockMvc.perform(get("/cvs/{publicId}", publicId).header(HttpHeaders.AUTHORIZATION, otherToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CV_NOT_FOUND"));
        mockMvc.perform(get("/cvs").header(HttpHeaders.AUTHORIZATION, otherToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void deleteAccount_userWithCvs_deletesUserCvsAndFiles() throws Exception {
        String token = bearer(registerAndLogin(EMAIL));
        upload(token).andExpect(status().isCreated());
        upload(token).andExpect(status().isCreated());
        assertThat(storedFiles()).hasSize(2);

        mockMvc.perform(delete("/users/me")
                        .header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"password": "%s"}
                                """.formatted(PASSWORD)))
                .andExpect(status().isNoContent());

        assertThat(countRows("user_account")).isZero();
        assertThat(countRows("cv")).isZero();
        assertThat(storedFiles()).isEmpty();
    }

    @Test
    void deleteAllForUser_transactionRolledBack_keepsRowsAndFiles() throws Exception {
        String token = bearer(registerAndLogin(EMAIL));
        upload(token).andExpect(status().isCreated());
        upload(token).andExpect(status().isCreated());
        Long userId = jdbcTemplate.queryForObject("select id from user_account where email = ?", Long.class, EMAIL);

        transactionTemplate.executeWithoutResult(transaction -> {
            cvApi.deleteAllForUser(userId);
            transaction.setRollbackOnly();
        });

        assertThat(countRows("cv")).isEqualTo(2);
        assertThat(storedFiles()).hasSize(2);
    }

    private MvcResult registerAndLogin(String email) throws Exception {
        postJson("/auth/register", credentialsBody(email)).andExpect(status().isCreated());
        return postJson("/auth/login", credentialsBody(email)).andExpect(status().isOk()).andReturn();
    }

    private ResultActions upload(String token) throws Exception {
        return mockMvc.perform(multipart("/cvs")
                .file(new MockMultipartFile("file", FILE_NAME, MediaType.APPLICATION_PDF_VALUE, PDF))
                .header(HttpHeaders.AUTHORIZATION, token));
    }

    private ResultActions postJson(String path, String body) throws Exception {
        return mockMvc.perform(post(path)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private long countRows(String table) {
        return jdbcTemplate.queryForObject("select count(*) from " + table, Long.class);
    }

    private List<Path> storedFiles() throws IOException {
        try (Stream<Path> files = Files.list(storageProperties.basePath())) {
            return files.toList();
        }
    }

    private static String credentialsBody(String email) {
        return """
                {"email": "%s", "password": "%s"}
                """.formatted(email, PASSWORD);
    }

    private static String bearer(MvcResult loginResult) throws Exception {
        return "Bearer " + JsonPath.read(loginResult.getResponse().getContentAsString(), "$.accessToken");
    }

    private static String publicIdFrom(MvcResult uploadResult) throws Exception {
        return JsonPath.read(uploadResult.getResponse().getContentAsString(), "$.publicId");
    }

    private static byte[] pdf(String text) {
        try (PDDocument document = new PDDocument()) {
            PDPage page = new PDPage();
            document.addPage(page);
            try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                content.beginText();
                content.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                content.newLineAtOffset(50, 700);
                content.showText(text);
                content.endText();
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            document.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
