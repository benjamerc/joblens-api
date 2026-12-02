package com.joblens.analysis;

import com.jayway.jsonpath.JsonPath;
import com.joblens.analysis.domain.analyzing.OfferAnalyzer;
import com.joblens.analysis.domain.entity.AnalysisResult;
import com.joblens.infrastructure.llm.LlmClientException;
import com.joblens.support.DatabaseCleaner;
import com.joblens.support.FlowIntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.UUID;

import static com.joblens.support.ApiErrorAssertions.expectError;
import static com.joblens.support.AuthFlowRequests.bearer;
import static com.joblens.support.AuthFlowRequests.deleteAccount;
import static com.joblens.support.AuthFlowRequests.registerAndLogin;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Not @Transactional on purpose: every request commits, so the JSONB result, the primary key and the deletion order
 * imposed by the foreign keys apply as in production. The analyzer is mocked so no test calls Groq, and the daily
 * limit is lowered so it can be reached with a few requests; both give this class its own context.
 */
@FlowIntegrationTest
@TestPropertySource(properties = "app.analysis.max-per-user-per-day=" + AnalysisFlowIntegrationTest.DAILY_LIMIT)
class AnalysisFlowIntegrationTest {

    static final int DAILY_LIMIT = 2;

    private static final String EMAIL = "analysis-flow@example.com";
    private static final String OTHER_EMAIL = "analysis-flow-other@example.com";
    private static final String PASSWORD = "secret-password";
    private static final String CV_TEXT = "Jane Doe, Java developer";
    private static final AnalysisResult RESULT = new AnalysisResult("Relevant for a backend profile",
            "Mention your Spring experience", "Five years of Java", "No Kubernetes", "Add your AWS projects");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private DatabaseCleaner databaseCleaner;

    @MockitoBean
    private OfferAnalyzer offerAnalyzer;

    @BeforeEach
    @AfterEach
    void cleanDatabase() {
        databaseCleaner.clean();
    }

    @Test
    void generate_processWithConfigurationCvAndEvaluatedOffer_returns201StoresJsonResultAndListsIt()
            throws Exception {
        String token = bearer(registerAndLogin(mockMvc, EMAIL, PASSWORD));
        AnalysableProcess process = analysableProcess(token);
        given(offerAnalyzer.analyze(any(), any(), any())).willReturn(RESULT);

        MvcResult result = postAnalysis(token, process)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.configurationPublicId").value(process.configurationPublicId()))
                .andExpect(jsonPath("$.configurationName").value("Java roles"))
                .andExpect(jsonPath("$.cvPublicId").value(process.cvPublicId().toString()))
                .andExpect(jsonPath("$.cvFileName").value("cv.pdf"))
                .andExpect(jsonPath("$.result.relevance").value(RESULT.relevance()))
                .andExpect(jsonPath("$.result.cvSuggestions").value(RESULT.cvSuggestions()))
                .andReturn();
        String analyzedAt = JsonPath.read(result.getResponse().getContentAsString(), "$.analyzedAt");

        verify(offerAnalyzer).analyze(argThat(offer -> offer.id().equals(process.offerId())), any(), eq(CV_TEXT));
        assertThat(jdbcTemplate.queryForObject("""
                select result ->> 'applicationTips' from analysis
                where search_process_id = ? and offer_id = ? and cv_id = ?""",
                String.class, process.searchProcessId(), process.offerId(), process.cvId()))
                .isEqualTo(RESULT.applicationTips());
        assertThat(jdbcTemplate.queryForObject("select created_at from analysis", OffsetDateTime.class).toInstant())
                .isEqualTo(Instant.parse(analyzedAt));
        getAnalyses(token, process)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].result.cvGaps").value(RESULT.cvGaps()))
                .andExpect(jsonPath("$[0].analyzedAt").value(analyzedAt));
    }

    @Test
    void generate_sameAnalysisSavedDuringLlmCall_returns409AnalysisAlreadyExistsAndKeepsOneRow() throws Exception {
        String token = bearer(registerAndLogin(mockMvc, EMAIL, PASSWORD));
        AnalysableProcess process = analysableProcess(token);
        // A concurrent request commits the same key while this one waits for the LLM, so only the primary key stops it.
        given(offerAnalyzer.analyze(any(), any(), any())).willAnswer(invocation -> {
            insertAnalysis(process);
            return RESULT;
        });

        expectError(postAnalysis(token, process), 409, "ANALYSIS_ALREADY_EXISTS",
                "The offer is already analyzed with the current configuration and CV of the search process",
                analysesPath(process));

        assertThat(countAnalyses()).isEqualTo(1);
    }

    @Test
    void generateAndList_otherUsersProcess_return404SearchProcessNotFoundWithoutAnalyzing() throws Exception {
        AnalysableProcess process = analysableProcess(bearer(registerAndLogin(mockMvc, EMAIL, PASSWORD)));
        String otherToken = bearer(registerAndLogin(mockMvc, OTHER_EMAIL, PASSWORD));

        expectError(postAnalysis(otherToken, process), 404, "SEARCH_PROCESS_NOT_FOUND", "Search process not found",
                analysesPath(process));
        expectError(getAnalyses(otherToken, process), 404, "SEARCH_PROCESS_NOT_FOUND", "Search process not found",
                analysesPath(process));

        verify(offerAnalyzer, never()).analyze(any(), any(), any());
        assertThat(countAnalyses()).isZero();
    }

    @Test
    void generate_llmCallFails_returns503AnalysisUnavailableAndStoresNothing() throws Exception {
        String token = bearer(registerAndLogin(mockMvc, EMAIL, PASSWORD));
        AnalysableProcess process = analysableProcess(token);
        given(offerAnalyzer.analyze(any(), any(), any())).willThrow(new LlmClientException("Groq is down"));

        expectError(postAnalysis(token, process), 503, "ANALYSIS_UNAVAILABLE",
                "The offer could not be analyzed right now. Please try again later", analysesPath(process));

        assertThat(countAnalyses()).isZero();
    }

    @Test
    void generate_userAtDailyLimit_returns429AnalysisLimitExceeded() throws Exception {
        String token = bearer(registerAndLogin(mockMvc, EMAIL, PASSWORD));
        AnalysableProcess process = analysableProcess(token);
        // Failed calls count too, so the limit is reached without saving anything that would answer 409.
        given(offerAnalyzer.analyze(any(), any(), any())).willThrow(new LlmClientException("Groq is down"));
        for (int i = 0; i < DAILY_LIMIT; i++) {
            postAnalysis(token, process).andExpect(status().isServiceUnavailable());
        }

        expectError(postAnalysis(token, process), 429, "ANALYSIS_LIMIT_EXCEEDED",
                "You have reached the maximum number of offer analyses allowed per day. Please try again later",
                analysesPath(process));
    }

    @Test
    void generate_afterChangingProcessCv_storesSecondAnalysisAndListsBothNewestFirst() throws Exception {
        String token = bearer(registerAndLogin(mockMvc, EMAIL, PASSWORD));
        AnalysableProcess process = analysableProcess(token);
        given(offerAnalyzer.analyze(any(), any(), any())).willReturn(RESULT);
        postAnalysis(token, process).andExpect(status().isCreated());
        UUID secondCv = assignNewCv(token, process.searchProcessPublicId(), userIdByEmail(EMAIL), "second-cv.pdf");

        postAnalysis(token, process)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.cvPublicId").value(secondCv.toString()));

        getAnalyses(token, process)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].cvFileName").value("second-cv.pdf"))
                .andExpect(jsonPath("$[1].cvFileName").value("cv.pdf"));
    }

    @Test
    void deleteSearchProcess_analysedProcess_removesOnlyItsAnalyses() throws Exception {
        String token = bearer(registerAndLogin(mockMvc, EMAIL, PASSWORD));
        AnalysableProcess deleted = analysableProcess(token);
        AnalysableProcess kept = analysableProcess(token);
        given(offerAnalyzer.analyze(any(), any(), any())).willReturn(RESULT);
        postAnalysis(token, deleted).andExpect(status().isCreated());
        postAnalysis(token, kept).andExpect(status().isCreated());

        mockMvc.perform(delete("/search-processes/{publicId}", deleted.searchProcessPublicId())
                        .header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isNoContent());

        assertThat(jdbcTemplate.queryForList("select search_process_id from analysis", Long.class))
                .containsExactly(kept.searchProcessId());
    }

    @Test
    void deleteAccount_userWithAnalyses_deletesAnalysesBeforeTheirCvAndConfiguration() throws Exception {
        String token = bearer(registerAndLogin(mockMvc, EMAIL, PASSWORD));
        AnalysableProcess process = analysableProcess(token);
        given(offerAnalyzer.analyze(any(), any(), any())).willReturn(RESULT);
        postAnalysis(token, process).andExpect(status().isCreated());

        deleteAccount(mockMvc, token, PASSWORD).andExpect(status().isNoContent());

        assertThat(countAnalyses()).isZero();
        assertThat(jdbcTemplate.queryForObject("select count(*) from user_account", Long.class)).isZero();
    }

    /**
     * A process of the token's user with a current configuration, a CV and an offer it has evaluated. The process,
     * configuration and CV go through the real endpoints; the CV and the offer rows are inserted with SQL, since
     * uploading a PDF or running an ingestion is not what these tests are about.
     */
    private AnalysableProcess analysableProcess(String token) throws Exception {
        String searchProcessPublicId = publicIdFrom(mockMvc.perform(post("/search-processes")
                        .header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Backend jobs"}
                                """))
                .andExpect(status().isCreated())
                .andReturn());
        String configurationPublicId = publicIdFrom(mockMvc.perform(
                        post("/search-processes/{searchProcessPublicId}/configurations", searchProcessPublicId)
                                .header(HttpHeaders.AUTHORIZATION, token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {"name": "Java roles", "jobPosition": "Backend developer"}
                                        """))
                .andExpect(status().isCreated())
                .andReturn());
        mockMvc.perform(put("/search-processes/{publicId}/configuration/{configurationPublicId}",
                        searchProcessPublicId, configurationPublicId)
                        .header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk());
        Long userId = jdbcTemplate.queryForObject("""
                select user_account_id from search_process where public_id = ?::uuid""",
                Long.class, searchProcessPublicId);
        UUID cvPublicId = assignNewCv(token, searchProcessPublicId, userId, "cv.pdf");
        Long searchProcessId = idByPublicId("search_process", searchProcessPublicId);
        Long configurationId = idByPublicId("configuration", configurationPublicId);
        Long offerId = insertEvaluatedOffer(searchProcessId, configurationId);
        return new AnalysableProcess(searchProcessPublicId, searchProcessId, configurationPublicId, configurationId,
                cvPublicId, idByPublicId("cv", cvPublicId.toString()), offerId,
                jdbcTemplate.queryForObject("select public_id from offer where id = ?", UUID.class, offerId));
    }

    // Inserted with SQL so this module's tests don't depend on the cv module's internals.
    private UUID assignNewCv(String token, String searchProcessPublicId, Long userId, String fileName)
            throws Exception {
        UUID cvPublicId = UUID.randomUUID();
        jdbcTemplate.update("""
                insert into cv (public_id, file_name, content, storage_key, user_account_id, created_at)
                values (?, ?, ?, ?, ?, now())""",
                cvPublicId, fileName, CV_TEXT, UUID.randomUUID().toString(), userId);
        mockMvc.perform(put("/search-processes/{publicId}/cv/{cvPublicId}", searchProcessPublicId, cvPublicId)
                        .header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk());
        return cvPublicId;
    }

    // Inserted with SQL so this module's tests don't depend on the offer module's internals.
    private Long insertEvaluatedOffer(Long searchProcessId, Long configurationId) {
        Long offerId = jdbcTemplate.queryForObject("""
                insert into offer (public_id, title, description, url, technologies, work_mode, job_platform,
                                   advertiser, publication_date, created_at)
                values (?, 'Backend developer', 'Java and Spring', ?, 'Java, Spring', 'REMOTE', 'GET_ON_BOARD',
                        'Acme', now(), now())
                returning id""", Long.class, UUID.randomUUID(), "https://example.com/jobs/" + UUID.randomUUID());
        jdbcTemplate.update("""
                insert into search_process_offer (search_process_id, offer_id, configuration_id, score,
                                                  justification, created_at)
                values (?, ?, ?, 80, 'Buen encaje', now())""", searchProcessId, offerId, configurationId);
        return offerId;
    }

    private void insertAnalysis(AnalysableProcess process) {
        jdbcTemplate.update("""
                insert into analysis (search_process_id, offer_id, configuration_id, cv_id, result, created_at)
                values (?, ?, ?, ?, '{}'::jsonb, now())""",
                process.searchProcessId(), process.offerId(), process.configurationId(), process.cvId());
    }

    private ResultActions postAnalysis(String token, AnalysableProcess process) throws Exception {
        return mockMvc.perform(post(analysesPath(process)).header(HttpHeaders.AUTHORIZATION, token));
    }

    private ResultActions getAnalyses(String token, AnalysableProcess process) throws Exception {
        return mockMvc.perform(get(analysesPath(process)).header(HttpHeaders.AUTHORIZATION, token));
    }

    private static String analysesPath(AnalysableProcess process) {
        return "/search-processes/" + process.searchProcessPublicId() + "/offers/" + process.offerPublicId()
                + "/analyses";
    }

    private Long idByPublicId(String table, String publicId) {
        return jdbcTemplate.queryForObject("select id from " + table + " where public_id = ?::uuid", Long.class,
                publicId);
    }

    private Long userIdByEmail(String email) {
        return jdbcTemplate.queryForObject("select id from user_account where email = ?", Long.class, email);
    }

    private long countAnalyses() {
        return jdbcTemplate.queryForObject("select count(*) from analysis", Long.class);
    }

    private static String publicIdFrom(MvcResult result) throws Exception {
        return JsonPath.read(result.getResponse().getContentAsString(), "$.publicId");
    }

    private record AnalysableProcess(String searchProcessPublicId, Long searchProcessId,
                                     String configurationPublicId, Long configurationId,
                                     UUID cvPublicId, Long cvId, Long offerId, UUID offerPublicId) {
    }
}
