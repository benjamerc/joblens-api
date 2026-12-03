package com.joblens.offer;

import com.joblens.infrastructure.llm.LlmClientException;
import com.joblens.offer.domain.scoring.OfferScore;
import com.joblens.offer.domain.scoring.OfferScorer;
import com.joblens.offer.domain.service.OfferCleanupService;
import com.joblens.offer.infrastructure.cleanup.OfferCleanupProperties;
import com.joblens.offer.infrastructure.cleanup.OfferCleanupScheduler;
import com.joblens.support.DatabaseCleaner;
import com.joblens.support.FlowIntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static com.joblens.support.ApiErrorAssertions.expectError;
import static com.joblens.support.AuthFlowRequests.bearer;
import static com.joblens.support.AuthFlowRequests.registerAndLogin;
import static com.joblens.support.SearchProcessFlowRequests.assignConfiguration;
import static com.joblens.support.SearchProcessFlowRequests.createSearchProcess;
import static com.joblens.support.SqlFixtures.persistEvaluation;
import static com.joblens.support.SqlFixtures.persistOffer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Not @Transactional on purpose: every request commits, so the read flag set by the detail, the favourite rows and
 * the primary key of search_process_offer apply as in production. The scorer is mocked so no test calls Groq, and
 * the daily evaluation limit is lowered so it can be reached with a few requests; both give this class its own
 * context.
 */
@FlowIntegrationTest
@TestPropertySource(properties = "app.offer.evaluation.max-per-user-per-day=" + OfferFlowIntegrationTest.DAILY_LIMIT)
class OfferFlowIntegrationTest {

    static final int DAILY_LIMIT = 2;

    private static final String EMAIL = "offer-flow@example.com";
    private static final String OTHER_EMAIL = "offer-flow-other@example.com";
    private static final String PASSWORD = "secret-password";
    private static final Instant NOW = Instant.now().truncatedTo(ChronoUnit.SECONDS);
    private static final Duration RETENTION = Duration.ofDays(365);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private DatabaseCleaner databaseCleaner;

    @Autowired
    private OfferCleanupService offerCleanupService;

    @Autowired
    private Clock clock;

    @MockitoBean
    private OfferScorer offerScorer;

    @BeforeEach
    @AfterEach
    void cleanDatabase() {
        databaseCleaner.clean();
    }

    @Test
    void list_scoreDescFirstPage_returnsProcessOffersWithConfigurationAndFlags() throws Exception {
        String token = bearer(registerAndLogin(mockMvc, EMAIL, PASSWORD));
        Process process = processWithConfiguration(token, "Java roles");
        Process otherProcess = processWithConfiguration(token, "Frontend roles");
        insertEvaluatedOffer(process, 60, NOW);
        Long high = insertEvaluatedOffer(process, 90, NOW.minus(2, ChronoUnit.HOURS));
        Long middle = insertEvaluatedOffer(process, 75, NOW.minus(1, ChronoUnit.HOURS));
        insertEvaluatedOffer(otherProcess, 99, NOW);
        insertFavourite(process, high);
        markRead(process, middle);

        listOffers(token, process, "?sort=score,desc&page=0&size=2")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[0].publicId").value(offerPublicId(high).toString()))
                .andExpect(jsonPath("$.content[0].score").value(90))
                .andExpect(jsonPath("$.content[0].configurationPublicId")
                        .value(process.configurationPublicId().toString()))
                .andExpect(jsonPath("$.content[0].configurationName").value("Java roles"))
                .andExpect(jsonPath("$.content[0].favourite").value(true))
                .andExpect(jsonPath("$.content[0].unread").value(true))
                .andExpect(jsonPath("$.content[1].publicId").value(offerPublicId(middle).toString()))
                .andExpect(jsonPath("$.content[1].favourite").value(false))
                .andExpect(jsonPath("$.content[1].unread").value(false))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2));
    }

    @Test
    void get_offerEvaluatedByTwoConfigurations_returnsHistoryNewestFirstAndMarksOnlyCurrentAsRead()
            throws Exception {
        String token = bearer(registerAndLogin(mockMvc, EMAIL, PASSWORD));
        Process first = processWithConfiguration(token, "Java roles");
        Long offerId = insertEvaluatedOffer(first, 60, NOW.minus(1, ChronoUnit.DAYS));
        Process second = withNewConfiguration(token, first, "Senior Java roles");
        insertEvaluation(second, offerId, 85, NOW);

        getOffer(token, first, offerId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.score").value(85))
                .andExpect(jsonPath("$.configurationName").value("Senior Java roles"))
                .andExpect(jsonPath("$.evaluations.length()").value(2))
                .andExpect(jsonPath("$.evaluations[0].configurationName").value("Senior Java roles"))
                .andExpect(jsonPath("$.evaluations[1].configurationName").value("Java roles"))
                .andExpect(jsonPath("$.evaluations[1].score").value(60));

        assertThat(storedUnread(second, offerId)).isFalse();
        assertThat(storedUnread(first, offerId)).isTrue();
    }

    @Test
    void getAndFavourite_otherUsersProcessOrOfferOfOtherProcess_return404AndStoreNothing() throws Exception {
        String token = bearer(registerAndLogin(mockMvc, EMAIL, PASSWORD));
        Process process = processWithConfiguration(token, "Java roles");
        Process otherProcess = processWithConfiguration(token, "Frontend roles");
        Long ownOffer = insertEvaluatedOffer(process, 60, NOW);
        Long otherProcessOffer = insertEvaluatedOffer(otherProcess, 70, NOW);
        String otherToken = bearer(registerAndLogin(mockMvc, OTHER_EMAIL, PASSWORD));

        expectError(getOffer(otherToken, process, ownOffer), 404, "SEARCH_PROCESS_NOT_FOUND",
                "Search process not found", offerPath(process, ownOffer));
        expectError(getOffer(token, process, otherProcessOffer), 404, "OFFER_NOT_FOUND", "Offer not found",
                offerPath(process, otherProcessOffer));
        expectError(putFavourite(token, process, otherProcessOffer), 404, "OFFER_NOT_FOUND", "Offer not found",
                offerPath(process, otherProcessOffer) + "/favourite");

        assertThat(countRows("favourite_offer")).isZero();
        assertThat(storedUnread(process, ownOffer)).isTrue();
    }

    @Test
    void favourite_addedTwiceThenRemoved_storesOneRowAndFiltersListingAccordingly() throws Exception {
        String token = bearer(registerAndLogin(mockMvc, EMAIL, PASSWORD));
        Process process = processWithConfiguration(token, "Java roles");
        Long favourite = insertEvaluatedOffer(process, 60, NOW);
        insertEvaluatedOffer(process, 70, NOW.minus(1, ChronoUnit.HOURS));

        putFavourite(token, process, favourite).andExpect(status().isNoContent());
        putFavourite(token, process, favourite).andExpect(status().isNoContent());

        assertThat(countRows("favourite_offer")).isEqualTo(1);
        listOffers(token, process, "?favourite=true")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].publicId").value(offerPublicId(favourite).toString()));
        mockMvc.perform(delete(offerPath(process, favourite) + "/favourite").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isNoContent());
        assertThat(countRows("favourite_offer")).isZero();
        listOffers(token, process, "?favourite=true")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void evaluate_afterChangingConfiguration_storesUnreadEvaluationAndKeepsHistory() throws Exception {
        String token = bearer(registerAndLogin(mockMvc, EMAIL, PASSWORD));
        Process first = processWithConfiguration(token, "Java roles");
        Long offerId = insertEvaluatedOffer(first, 60, NOW.minus(1, ChronoUnit.DAYS));
        markRead(first, offerId);
        Process second = withNewConfiguration(token, first, "Senior Java roles");
        given(offerScorer.score(any(), any())).willReturn(new OfferScore(85, "Encaja mejor"));

        postEvaluation(token, first, offerId)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.configurationPublicId").value(second.configurationPublicId().toString()))
                .andExpect(jsonPath("$.configurationName").value("Senior Java roles"))
                .andExpect(jsonPath("$.score").value(85))
                .andExpect(jsonPath("$.justification").value("Encaja mejor"));

        verify(offerScorer).score(argThat(offer -> offer.getId().equals(offerId)), any());
        assertThat(storedUnread(second, offerId)).isTrue();
        assertThat(storedUnread(first, offerId)).isFalse();
        listOffers(token, first, "")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].score").value(85))
                .andExpect(jsonPath("$.content[0].unread").value(true));
    }

    @Test
    void evaluate_sameEvaluationSavedDuringLlmCall_returns409EvaluationAlreadyExistsAndKeepsOneRow()
            throws Exception {
        String token = bearer(registerAndLogin(mockMvc, EMAIL, PASSWORD));
        Process first = processWithConfiguration(token, "Java roles");
        Long offerId = insertEvaluatedOffer(first, 60, NOW.minus(1, ChronoUnit.DAYS));
        Process second = withNewConfiguration(token, first, "Senior Java roles");
        // A concurrent request commits the same key while this one waits for the LLM, so only the primary key stops it.
        given(offerScorer.score(any(), any())).willAnswer(invocation -> {
            insertEvaluation(second, offerId, 70, NOW);
            return new OfferScore(85, "Encaja mejor");
        });

        expectError(postEvaluation(token, first, offerId), 409, "EVALUATION_ALREADY_EXISTS",
                "The offer is already evaluated with the current configuration of the search process",
                offerPath(first, offerId) + "/evaluations");

        assertThat(countRows("search_process_offer")).isEqualTo(2);
    }

    @Test
    void evaluate_llmFailuresUpToDailyLimit_return503ThenLimitReturns429AndStoreNothing() throws Exception {
        String token = bearer(registerAndLogin(mockMvc, EMAIL, PASSWORD));
        Process first = processWithConfiguration(token, "Java roles");
        Long offerId = insertEvaluatedOffer(first, 60, NOW.minus(1, ChronoUnit.DAYS));
        withNewConfiguration(token, first, "Senior Java roles");
        // Failed calls count too, so the limit is reached without saving anything that would answer 409.
        given(offerScorer.score(any(), any())).willThrow(new LlmClientException("Groq is down"));
        for (int i = 0; i < DAILY_LIMIT; i++) {
            expectError(postEvaluation(token, first, offerId), 503, "EVALUATION_UNAVAILABLE",
                    "The offer could not be evaluated right now. Please try again later",
                    offerPath(first, offerId) + "/evaluations");
        }

        expectError(postEvaluation(token, first, offerId), 429, "EVALUATION_LIMIT_EXCEEDED",
                "You have reached the maximum number of offer evaluations allowed per day. Please try again later",
                offerPath(first, offerId) + "/evaluations");

        assertThat(countRows("search_process_offer")).isEqualTo(1);
    }

    // The relinked offer was stored long ago, but the other process evaluated it recently (as an ingestion would after
    // linking it), so it stays with every row of both processes.
    @Test
    void cleanup_oldOffersWithAndWithoutRecentEvaluations_deletesOnlyThoseNotEvaluatedWithinRetentionWithTheirRows()
            throws Exception {
        String token = bearer(registerAndLogin(mockMvc, EMAIL, PASSWORD));
        String otherToken = bearer(registerAndLogin(mockMvc, OTHER_EMAIL, PASSWORD));
        Process process = processWithConfiguration(token, "Java roles");
        Process otherProcess = processWithConfiguration(otherToken, "Frontend roles");
        Long cvId = insertCv(process);
        Long otherCvId = insertCv(otherProcess);
        Long oldOffer = insertEvaluatedOffer(process, 70, NOW.minus(400, ChronoUnit.DAYS));
        insertEvaluation(otherProcess, oldOffer, 60, NOW.minus(366, ChronoUnit.DAYS));
        insertFavourite(process, oldOffer);
        insertAnalysis(process, oldOffer, cvId);
        Long relinkedOffer = insertEvaluatedOffer(process, 75, NOW.minus(400, ChronoUnit.DAYS));
        insertEvaluation(otherProcess, relinkedOffer, 85, NOW);
        insertFavourite(otherProcess, relinkedOffer);
        insertAnalysis(otherProcess, relinkedOffer, otherCvId);
        Long recentOffer = insertEvaluatedOffer(process, 80, NOW);
        insertEvaluation(otherProcess, recentOffer, 65, NOW);
        insertFavourite(process, recentOffer);
        insertAnalysis(process, recentOffer, cvId);
        Long offerWithoutEvaluations = persistOffer(jdbcTemplate);
        setStoredAt(oldOffer, NOW.minus(400, ChronoUnit.DAYS));
        setStoredAt(relinkedOffer, NOW.minus(400, ChronoUnit.DAYS));
        setStoredAt(recentOffer, NOW.minus(364, ChronoUnit.DAYS));
        setStoredAt(offerWithoutEvaluations, NOW.minus(366, ChronoUnit.DAYS));

        cleanupJob().runCleanup();

        assertThat(jdbcTemplate.queryForList("select id from offer", Long.class))
                .containsExactlyInAnyOrder(relinkedOffer, recentOffer);
        assertThat(offerIdsOf("search_process_offer", process)).containsExactlyInAnyOrder(relinkedOffer, recentOffer);
        assertThat(offerIdsOf("search_process_offer", otherProcess))
                .containsExactlyInAnyOrder(relinkedOffer, recentOffer);
        assertThat(offerIdsOf("favourite_offer", process)).containsExactly(recentOffer);
        assertThat(offerIdsOf("favourite_offer", otherProcess)).containsExactly(relinkedOffer);
        assertThat(offerIdsOf("analysis", process)).containsExactly(recentOffer);
        assertThat(offerIdsOf("analysis", otherProcess)).containsExactly(relinkedOffer);
        assertThat(countRows("user_account")).isEqualTo(2);
        assertThat(countRows("search_process")).isEqualTo(2);
        assertThat(countRows("configuration")).isEqualTo(2);
        assertThat(countRows("cv")).isEqualTo(2);
        listOffers(token, process, "")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.totalElements").value(2));
    }

    /**
     * A process of the token's user whose current configuration is a new one with that name. The process and the
     * assignment go through the real endpoints; the configuration is inserted with SQL, since creating it is covered
     * by the configuration flow tests.
     */
    private Process processWithConfiguration(String token, String configurationName) throws Exception {
        UUID publicId = createSearchProcess(mockMvc, token, "Backend jobs");
        Long id = jdbcTemplate.queryForObject("select id from search_process where public_id = ?", Long.class,
                publicId);
        return withNewConfiguration(token, new Process(publicId, id, null, null), configurationName);
    }

    // Same process, with a new configuration assigned as the current one.
    private Process withNewConfiguration(String token, Process process, String configurationName) throws Exception {
        UUID configurationPublicId = UUID.randomUUID();
        Long configurationId = jdbcTemplate.queryForObject("""
                insert into configuration (public_id, name, job_position, search_process_id, created_at)
                values (?, ?, 'Backend developer', ?, now())
                returning id""", Long.class, configurationPublicId, configurationName, process.id());
        assignConfiguration(mockMvc, token, process.publicId(), configurationPublicId).andExpect(status().isOk());
        return new Process(process.publicId(), process.id(), configurationPublicId, configurationId);
    }

    // Inserted with SQL so this module's flow tests don't depend on an ingestion run.
    private Long insertEvaluatedOffer(Process process, int score, Instant receivedAt) {
        Long offerId = persistOffer(jdbcTemplate);
        insertEvaluation(process, offerId, score, receivedAt);
        return offerId;
    }

    private void insertEvaluation(Process process, Long offerId, int score, Instant receivedAt) {
        persistEvaluation(jdbcTemplate, process.id(), offerId, process.configurationId(), score, receivedAt);
    }

    private void insertFavourite(Process process, Long offerId) {
        jdbcTemplate.update("""
                insert into favourite_offer (search_process_id, offer_id, created_at)
                values (?, ?, now())""", process.id(), offerId);
    }

    private void markRead(Process process, Long offerId) {
        jdbcTemplate.update("""
                update search_process_offer set is_unread = false
                where search_process_id = ? and offer_id = ? and configuration_id = ?""",
                process.id(), offerId, process.configurationId());
    }

    private Boolean storedUnread(Process process, Long offerId) {
        return jdbcTemplate.queryForObject("""
                select is_unread from search_process_offer
                where search_process_id = ? and offer_id = ? and configuration_id = ?""",
                Boolean.class, process.id(), offerId, process.configurationId());
    }

    private UUID offerPublicId(Long offerId) {
        return jdbcTemplate.queryForObject("select public_id from offer where id = ?", UUID.class, offerId);
    }

    private ResultActions listOffers(String token, Process process, String query) throws Exception {
        return mockMvc.perform(get("/api/v1/search-processes/" + process.publicId() + "/offers" + query)
                .header(HttpHeaders.AUTHORIZATION, token));
    }

    private ResultActions getOffer(String token, Process process, Long offerId) throws Exception {
        return mockMvc.perform(get(offerPath(process, offerId)).header(HttpHeaders.AUTHORIZATION, token));
    }

    private ResultActions putFavourite(String token, Process process, Long offerId) throws Exception {
        return mockMvc.perform(put(offerPath(process, offerId) + "/favourite")
                .header(HttpHeaders.AUTHORIZATION, token));
    }

    private ResultActions postEvaluation(String token, Process process, Long offerId) throws Exception {
        return mockMvc.perform(post(offerPath(process, offerId) + "/evaluations")
                .header(HttpHeaders.AUTHORIZATION, token));
    }

    private String offerPath(Process process, Long offerId) {
        return "/api/v1/search-processes/" + process.publicId() + "/offers/" + offerPublicId(offerId);
    }

    /**
     * The cleanup job does not exist in the test profile, so it is built with the context's service and clock. A
     * batch size of 1 makes the run take several batches.
     */
    private OfferCleanupScheduler cleanupJob() {
        return new OfferCleanupScheduler(offerCleanupService,
                new OfferCleanupProperties(true, "0 0 4 * * *", RETENTION, 1), clock);
    }

    // Overwrites the created_at that persistOffer set to now().
    private void setStoredAt(Long offerId, Instant storedAt) {
        jdbcTemplate.update("update offer set created_at = ? where id = ?", storedAt.atOffset(ZoneOffset.UTC),
                offerId);
    }

    // Inserted with SQL so this module's tests don't depend on the cv module's internals.
    private Long insertCv(Process process) {
        Long userId = jdbcTemplate.queryForObject("select user_account_id from search_process where id = ?",
                Long.class, process.id());
        return jdbcTemplate.queryForObject("""
                insert into cv (public_id, file_name, content, storage_key, user_account_id, created_at)
                values (?, 'cv.pdf', 'Jane Doe', ?, ?, now())
                returning id""", Long.class, UUID.randomUUID(), UUID.randomUUID().toString(), userId);
    }

    // Inserted with SQL so this module's tests don't depend on the analysis module's Analysis entity.
    private void insertAnalysis(Process process, Long offerId, Long cvId) {
        jdbcTemplate.update("""
                insert into analysis (search_process_id, offer_id, configuration_id, cv_id, result, created_at)
                values (?, ?, ?, ?, '{}'::jsonb, now())""", process.id(), offerId, process.configurationId(), cvId);
    }

    private List<Long> offerIdsOf(String table, Process process) {
        return jdbcTemplate.queryForList("select offer_id from " + table + " where search_process_id = ?",
                Long.class, process.id());
    }

    private long countRows(String table) {
        return jdbcTemplate.queryForObject("select count(*) from " + table, Long.class);
    }

    private record Process(UUID publicId, Long id, UUID configurationPublicId, Long configurationId) {
    }
}
