package com.joblens.offer;

import com.joblens.infrastructure.llm.LlmClientException;
import com.joblens.offer.domain.entity.Offer;
import com.joblens.offer.domain.normalization.OfferNormalizer;
import com.joblens.offer.domain.scoring.OfferScore;
import com.joblens.offer.domain.scoring.OfferScorer;
import com.joblens.offer.domain.service.OfferCleanupService;
import com.joblens.offer.infrastructure.cleanup.OfferCleanupProperties;
import com.joblens.offer.infrastructure.cleanup.OfferCleanupScheduler;
import com.joblens.offer.infrastructure.getonboard.GetOnBoardClient;
import com.joblens.offer.infrastructure.getonboard.GetOnBoardIngestionScheduler;
import com.joblens.offer.infrastructure.getonboard.GetOnBoardIngestionService;
import com.joblens.offer.infrastructure.getonboard.IngestionSummary;
import com.joblens.offer.infrastructure.getonboard.dto.GetOnBoardJob;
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

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import static com.joblens.support.AuthFlowRequests.bearer;
import static com.joblens.support.AuthFlowRequests.registerAndLogin;
import static com.joblens.support.SearchProcessFlowRequests.assignConfiguration;
import static com.joblens.support.SearchProcessFlowRequests.createSearchProcess;
import static com.joblens.support.SqlFixtures.persistEvaluation;
import static com.joblens.support.SqlFixtures.persistOffer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willAnswer;
import static org.mockito.BDDMockito.willReturn;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Not @Transactional on purpose: the ingestion commits each save on its own, so later runs, the listing and the
 * cleanup read what earlier runs stored, as in production. Ingestion is enabled so the listener and the scheduler
 * exist, but no test calls Get on Board or Groq: the client, the normalizer and the scorer are mocked. The periodic
 * cycle never fires by itself (the tests call it), there is no wait between offers, and the immediate-ingestion limit
 * is lowered so it can be reached with a few processes; all of this gives this class its own context.
 */
@FlowIntegrationTest
@TestPropertySource(properties = {
        "app.offer.ingestion.enabled=true",
        "app.offer.ingestion.delay-between-offers=0s",
        "app.offer.ingestion.interval=3650d",
        "app.offer.ingestion.initial-delay=3650d",
        "app.offer.immediate-ingestion.max-per-user-per-day="
                + GetOnBoardIngestionFlowIntegrationTest.IMMEDIATE_DAILY_LIMIT})
class GetOnBoardIngestionFlowIntegrationTest {

    static final int IMMEDIATE_DAILY_LIMIT = 2;

    private static final String EMAIL = "ingestion-flow@example.com";
    private static final String OTHER_EMAIL = "ingestion-flow-other@example.com";
    private static final String PASSWORD = "secret-password";
    private static final String URL_1 = "https://www.getonbrd.com/jobs/1";
    private static final String URL_2 = "https://www.getonbrd.com/jobs/2";
    private static final String URL_3 = "https://www.getonbrd.com/jobs/3";
    private static final long PUBLISHED_AT = 1793993376L;
    private static final Instant NOW = Instant.now().truncatedTo(ChronoUnit.SECONDS);
    private static final Duration ASYNC_TIMEOUT = Duration.ofSeconds(10);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private DatabaseCleaner databaseCleaner;

    @Autowired
    private GetOnBoardIngestionService ingestionService;

    @Autowired
    private GetOnBoardIngestionScheduler ingestionScheduler;

    @Autowired
    private OfferCleanupService offerCleanupService;

    @Autowired
    private Clock clock;

    @MockitoBean
    private GetOnBoardClient getOnBoardClient;

    @MockitoBean
    private OfferNormalizer offerNormalizer;

    @MockitoBean
    private OfferScorer offerScorer;

    @BeforeEach
    @AfterEach
    void cleanDatabase() {
        databaseCleaner.clean();
    }

    @BeforeEach
    void givenWorkingLlm() {
        willAnswer(invocation -> {
            invocation.<Offer>getArgument(0).completeNormalization("Senior", "Chile");
            return null;
        }).given(offerNormalizer).normalize(any(), any());
        // Stubbed without calling the mock, so the argThat stubs of a test never see null arguments.
        willReturn(new OfferScore(80, "Buen encaje")).given(offerScorer).score(any(), any());
    }

    @Test
    void run_newOffersRunTwice_storesNormalizedOffersAndEvaluationsOnceAndListsThem() throws Exception {
        String token = bearer(registerAndLogin(mockMvc, EMAIL, PASSWORD));
        Process process = processWithConfiguration(token, "Java roles");
        givenFetchedJobs(job(URL_1, "fully_remote"), job(URL_2, "hybrid"));

        IngestionSummary first = ingestionService.run(process.id());
        IngestionSummary second = ingestionService.run(process.id());

        assertThat(first).isEqualTo(new IngestionSummary(2, 2, 0, 0));
        assertThat(second).isEqualTo(new IngestionSummary(2, 0, 2, 0));
        assertThat(jdbcTemplate.queryForList("select url, experience, location, work_mode from offer"))
                .extracting(row -> tuple(row.get("url"), row.get("experience"), row.get("location"),
                        row.get("work_mode")))
                .containsExactlyInAnyOrder(tuple(URL_1, "Senior", "Chile", "REMOTE"),
                        tuple(URL_2, "Senior", "Chile", "HYBRID"));
        assertThat(evaluationsOf(process))
                .containsOnly(Map.entry(URL_1, process.configurationId()),
                        Map.entry(URL_2, process.configurationId()));
        verify(offerScorer, times(2))
                .score(any(), argThat(criteria -> criteria.jobPosition().equals("Backend developer")));
        mockMvc.perform(get("/api/v1/search-processes/" + process.publicId() + "/offers")
                        .header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].configurationPublicId")
                        .value(process.configurationPublicId().toString()))
                .andExpect(jsonPath("$.content[0].configurationName").value("Java roles"))
                .andExpect(jsonPath("$.content[0].score").value(80))
                .andExpect(jsonPath("$.content[0].justification").value("Buen encaje"))
                .andExpect(jsonPath("$.content[0].experience").value("Senior"))
                .andExpect(jsonPath("$.content[0].unread").value(true))
                .andExpect(jsonPath("$.content[1].configurationName").value("Java roles"));
    }

    // The offer evaluated by this process under its earlier configuration is skipped; the one only another process
    // evaluated is linked to this one with the current configuration. Neither is normalized or stored again.
    @Test
    void run_storedOffers_reusesThemAndSkipsOnlyThoseThisProcessEvaluatedUnderAnyConfiguration() throws Exception {
        String token = bearer(registerAndLogin(mockMvc, EMAIL, PASSWORD));
        Process earlier = processWithConfiguration(token, "Java roles");
        Process process = withNewConfiguration(earlier, "Senior Java roles");
        Process otherProcess = processWithConfiguration(bearer(registerAndLogin(mockMvc, OTHER_EMAIL, PASSWORD)),
                "Frontend roles");
        Long evaluatedByOther = insertEvaluatedOffer(otherProcess);
        Long evaluatedEarlier = insertEvaluatedOffer(earlier);
        givenFetchedJobs(job(urlOf(evaluatedByOther), "fully_remote"), job(urlOf(evaluatedEarlier), "fully_remote"));

        IngestionSummary summary = ingestionService.run(process.id());

        assertThat(summary).isEqualTo(new IngestionSummary(2, 1, 1, 0));
        assertThat(countRows("offer")).isEqualTo(2);
        assertThat(evaluationsOf(process))
                .containsOnly(Map.entry(urlOf(evaluatedByOther), process.configurationId()),
                        Map.entry(urlOf(evaluatedEarlier), earlier.configurationId()));
        assertThat(evaluationsOf(otherProcess))
                .containsExactly(Map.entry(urlOf(evaluatedByOther), otherProcess.configurationId()));
        verify(offerNormalizer, never()).normalize(any(), any());
    }

    // A failed offer leaves no evaluation behind, so the next run tries it again: the offer the normalizer rejected is
    // stored then, and the one the scorer rejected is scored without being normalized again.
    @Test
    void run_normalizerAndScorerFailOnDifferentOffers_storesNothingPartialAndNextRunRetriesThem() throws Exception {
        String token = bearer(registerAndLogin(mockMvc, EMAIL, PASSWORD));
        Process process = processWithConfiguration(token, "Java roles");
        givenFetchedJobs(job(URL_1, "fully_remote"), job(URL_2, "fully_remote"), job(URL_3, "fully_remote"));
        willThrow(new LlmClientException("Groq is down")).given(offerNormalizer)
                .normalize(argThat(offer -> offer.getUrl().equals(URL_1)), any());
        willThrow(new LlmClientException("Groq is down")).given(offerScorer)
                .score(argThat(offer -> offer.getUrl().equals(URL_2)), any());

        IngestionSummary failing = ingestionService.run(process.id());

        assertThat(failing).isEqualTo(new IngestionSummary(3, 1, 0, 2));
        assertThat(jdbcTemplate.queryForList("select url from offer", String.class))
                .containsExactlyInAnyOrder(URL_2, URL_3);
        assertThat(evaluationsOf(process)).containsOnlyKeys(URL_3);

        givenWorkingLlm();
        IngestionSummary retry = ingestionService.run(process.id());

        assertThat(retry).isEqualTo(new IngestionSummary(3, 2, 1, 0));
        assertThat(evaluationsOf(process)).containsOnlyKeys(URL_1, URL_2, URL_3);
        verify(offerNormalizer, times(1)).normalize(argThat(offer -> offer.getUrl().equals(URL_2)), any());
    }

    @Test
    void runCycle_activePausedAndUnconfiguredProcesses_ingestsOnlyActiveProcessWithConfiguration() throws Exception {
        String token = bearer(registerAndLogin(mockMvc, EMAIL, PASSWORD));
        Process active = processWithConfiguration(token, "Java roles");
        Process paused = processWithConfiguration(token, "Frontend roles");
        mockMvc.perform(post("/api/v1/search-processes/" + paused.publicId() + "/pause")
                        .header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk());
        createSearchProcess(mockMvc, token, "Unconfigured jobs");
        givenFetchedJobs(job(URL_1, "fully_remote"));

        ingestionScheduler.runCycle();

        assertThat(jdbcTemplate.queryForList("select search_process_id from search_process_offer", Long.class))
                .containsExactly(active.id());
    }

    // Each process is awaited before the next one is activated, so the runs reach the limiter in order. The run over
    // the limit has no visible effect, so the test waits a moment to make sure it never fetches.
    @Test
    void assignConfiguration_firstConfigurationsBeyondDailyLimit_ingestInBackgroundUntilLimitThenSkip()
            throws Exception {
        String token = bearer(registerAndLogin(mockMvc, EMAIL, PASSWORD));
        givenFetchedJobs(job(URL_1, "fully_remote"));
        for (int i = 0; i < IMMEDIATE_DAILY_LIMIT; i++) {
            Process process = activatedProcess(token, "Java roles " + i);
            awaitEvaluations(process, 1);
        }

        Process overLimit = activatedProcess(token, "Java roles over the limit");

        verify(getOnBoardClient, after(1000).times(IMMEDIATE_DAILY_LIMIT)).fetchOffers(any());
        assertThat(evaluationsOf(overLimit)).isEmpty();
        assertThat(countRows("search_process_offer")).isEqualTo(IMMEDIATE_DAILY_LIMIT);
    }

    // The offer was stored long before the retention, but fetching it again links it to the process with a new
    // evaluation, so the cleanup keeps it.
    @Test
    void run_offerStoredBeforeRetentionFetchedAgain_isEvaluatedAndKeptByCleanup() throws Exception {
        String token = bearer(registerAndLogin(mockMvc, EMAIL, PASSWORD));
        Process process = processWithConfiguration(token, "Java roles");
        Long oldOffer = persistOffer(jdbcTemplate);
        Long staleOffer = persistOffer(jdbcTemplate);
        setStoredAt(oldOffer, NOW.minus(400, ChronoUnit.DAYS));
        setStoredAt(staleOffer, NOW.minus(400, ChronoUnit.DAYS));
        givenFetchedJobs(job(urlOf(oldOffer), "fully_remote"));

        IngestionSummary summary = ingestionService.run(process.id());
        cleanupJob().runCleanup();

        assertThat(summary).isEqualTo(new IngestionSummary(1, 1, 0, 0));
        assertThat(jdbcTemplate.queryForList("select id from offer", Long.class)).containsExactly(oldOffer);
        assertThat(evaluationsOf(process)).containsOnlyKeys(urlOf(oldOffer));
    }

    /**
     * A process of the token's user whose current configuration is a new one with that name. The process goes
     * through the real endpoint; the configuration is inserted and made current with SQL, so no immediate ingestion
     * starts in the background while the test runs its own.
     */
    private Process processWithConfiguration(String token, String configurationName) throws Exception {
        UUID publicId = createSearchProcess(mockMvc, token, "Backend jobs");
        Long id = jdbcTemplate.queryForObject("select id from search_process where public_id = ?", Long.class,
                publicId);
        return withNewConfiguration(new Process(publicId, id, null, null), configurationName);
    }

    // Same process, with a new configuration made current with SQL.
    private Process withNewConfiguration(Process process, String configurationName) {
        Process configured = withInsertedConfiguration(process, configurationName);
        jdbcTemplate.update("update search_process set current_configuration_id = ? where id = ?",
                configured.configurationId(), process.id());
        return configured;
    }

    // A new process whose first configuration is assigned through the real endpoint, which starts the immediate
    // ingestion in the background.
    private Process activatedProcess(String token, String configurationName) throws Exception {
        UUID publicId = createSearchProcess(mockMvc, token, "Backend jobs");
        Long id = jdbcTemplate.queryForObject("select id from search_process where public_id = ?", Long.class,
                publicId);
        Process process = withInsertedConfiguration(new Process(publicId, id, null, null), configurationName);
        assignConfiguration(mockMvc, token, publicId, process.configurationPublicId()).andExpect(status().isOk());
        return process;
    }

    // Inserted with SQL, since creating configurations is covered by the configuration flow tests.
    private Process withInsertedConfiguration(Process process, String configurationName) {
        UUID configurationPublicId = UUID.randomUUID();
        Long configurationId = jdbcTemplate.queryForObject("""
                insert into configuration (public_id, name, job_position, search_process_id, created_at)
                values (?, ?, 'Backend developer', ?, now())
                returning id""", Long.class, configurationPublicId, configurationName, process.id());
        return new Process(process.publicId(), process.id(), configurationPublicId, configurationId);
    }

    private Long insertEvaluatedOffer(Process process) {
        Long offerId = persistOffer(jdbcTemplate);
        persistEvaluation(jdbcTemplate, process.id(), offerId, process.configurationId(), 60,
                NOW.minus(1, ChronoUnit.DAYS));
        return offerId;
    }

    private void givenFetchedJobs(GetOnBoardJob... jobs) {
        given(getOnBoardClient.fetchOffers(any())).willReturn(List.of(jobs));
    }

    private static GetOnBoardJob job(String url, String remoteModality) {
        return new GetOnBoardJob(url,
                new GetOnBoardJob.Attributes("Desarrollador Java", "<p>Buscamos un desarrollador Java.</p>",
                        null, null, null, null, remoteModality, List.of("Chile"), PUBLISHED_AT, null, null, null,
                        null, null),
                new GetOnBoardJob.Links(url));
    }

    // Offer url to configuration id of each evaluation of the process.
    private Map<String, Long> evaluationsOf(Process process) {
        return jdbcTemplate.query("""
                        select o.url, spo.configuration_id from search_process_offer spo
                        join offer o on o.id = spo.offer_id
                        where spo.search_process_id = ?""",
                (rs, rowNum) -> Map.entry(rs.getString("url"), rs.getLong("configuration_id")), process.id())
                .stream()
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    // The immediate ingestion commits in the background, after the request that started it has answered.
    private void awaitEvaluations(Process process, int expected) throws InterruptedException {
        Instant deadline = Instant.now().plus(ASYNC_TIMEOUT);
        while (evaluationsOf(process).size() < expected && Instant.now().isBefore(deadline)) {
            Thread.sleep(50);
        }
        assertThat(evaluationsOf(process)).hasSize(expected);
    }

    private String urlOf(Long offerId) {
        return jdbcTemplate.queryForObject("select url from offer where id = ?", String.class, offerId);
    }

    // Overwrites the created_at that persistOffer set to now().
    private void setStoredAt(Long offerId, Instant storedAt) {
        jdbcTemplate.update("update offer set created_at = ? where id = ?", storedAt.atOffset(ZoneOffset.UTC),
                offerId);
    }

    // The cleanup job does not exist in the test profile, so it is built with the context's service and clock.
    private OfferCleanupScheduler cleanupJob() {
        return new OfferCleanupScheduler(offerCleanupService,
                new OfferCleanupProperties(true, "0 0 4 * * *", Duration.ofDays(365), 500), clock);
    }

    private long countRows(String table) {
        return jdbcTemplate.queryForObject("select count(*) from " + table, Long.class);
    }

    private record Process(UUID publicId, Long id, UUID configurationPublicId, Long configurationId) {
    }
}
