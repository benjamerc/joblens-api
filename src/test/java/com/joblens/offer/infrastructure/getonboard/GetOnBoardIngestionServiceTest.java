package com.joblens.offer.infrastructure.getonboard;

import com.joblens.configuration.api.ConfigurationApi;
import com.joblens.configuration.api.ConfigurationCriteria;
import com.joblens.configuration.api.ConfigurationWorkMode;
import com.joblens.infrastructure.llm.LlmClientException;
import com.joblens.offer.domain.entity.Offer;
import com.joblens.offer.domain.entity.SearchProcessOffer;
import com.joblens.offer.domain.entity.SearchProcessOfferId;
import com.joblens.offer.domain.entity.WorkMode;
import com.joblens.offer.domain.exception.GetOnBoardClientException;
import com.joblens.offer.domain.normalization.OfferNormalizer;
import com.joblens.offer.domain.repository.OfferRepository;
import com.joblens.offer.domain.repository.SearchProcessOfferRepository;
import com.joblens.offer.domain.scoring.OfferScore;
import com.joblens.offer.domain.scoring.OfferScorer;
import com.joblens.offer.domain.scoring.ScoringCriteria;
import com.joblens.offer.domain.service.OfferEvaluator;
import com.joblens.offer.infrastructure.getonboard.dto.GetOnBoardJob;
import com.joblens.searchprocess.api.SearchProcessApi;
import com.joblens.searchprocess.api.SearchProcessCurrentState;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.AdditionalAnswers.returnsFirstArg;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GetOnBoardIngestionServiceTest {

    private static final long SEARCH_PROCESS_ID = 3L;
    private static final long USER_ID = 42L;
    private static final long CONFIGURATION_ID = 11L;
    private static final long PUBLISHED_AT = 1793993376L;
    private static final String JOB_POSITION = "Java developer";
    private static final IngestionSummary NOTHING_INGESTED = new IngestionSummary(0, 0, 0, 0);
    private static final OfferScore SCORE = new OfferScore(85, "Encaja bien con Java y Spring Boot.");
    // What criteriaWithWorkMode(null), used by givenActiveProcessWithCriteria, maps to.
    private static final ScoringCriteria DEFAULT_SCORING_CRITERIA =
            new ScoringCriteria(JOB_POSITION, null, null, null, null, null, null);

    @Mock
    private SearchProcessApi searchProcessApi;

    @Mock
    private ConfigurationApi configurationApi;

    @Mock
    private GetOnBoardClient getOnBoardClient;

    @Mock
    private OfferNormalizer offerNormalizer;

    @Mock
    private OfferScorer offerScorer;

    @Mock
    private OfferRepository offerRepository;

    @Mock
    private SearchProcessOfferRepository searchProcessOfferRepository;

    private final GetOnBoardJobMapper jobMapper = new GetOnBoardJobMapper();

    private final AtomicLong nextOfferId = new AtomicLong(100);

    // A limit of one makes a single recorded attempt observable: the next tryAcquire returns false.
    private final ImmediateIngestionRateLimiter immediateIngestionRateLimiter = new ImmediateIngestionRateLimiter(
            new ImmediateIngestionLimitProperties(1), Clock.fixed(Instant.parse("2026-03-01T10:00:00Z"), ZoneOffset.UTC));

    private GetOnBoardIngestionService ingestionService;

    @BeforeEach
    void setUp() {
        ingestionService = serviceWithMaxOffersPerRun(20);
    }

    // process state

    @Test
    void run_processNotFound_returnsZeroSummaryAndCallsNothingElse() {
        when(searchProcessApi.findCurrentStateById(SEARCH_PROCESS_ID)).thenReturn(Optional.empty());

        assertThat(ingestionService.run(SEARCH_PROCESS_ID)).isEqualTo(NOTHING_INGESTED);

        verifyNothingCalledAfterProcessLookup();
    }

    @Test
    void run_pausedProcess_returnsZeroSummaryAndCallsNothingElse() {
        when(searchProcessApi.findCurrentStateById(SEARCH_PROCESS_ID))
                .thenReturn(Optional.of(new SearchProcessCurrentState(false, CONFIGURATION_ID, null)));

        assertThat(ingestionService.run(SEARCH_PROCESS_ID)).isEqualTo(NOTHING_INGESTED);

        verifyNothingCalledAfterProcessLookup();
    }

    @Test
    void run_processWithoutConfiguration_returnsZeroSummaryAndCallsNothingElse() {
        when(searchProcessApi.findCurrentStateById(SEARCH_PROCESS_ID))
                .thenReturn(Optional.of(new SearchProcessCurrentState(true, null, null)));

        assertThat(ingestionService.run(SEARCH_PROCESS_ID)).isEqualTo(NOTHING_INGESTED);

        verifyNothingCalledAfterProcessLookup();
    }

    @Test
    void run_configurationNotFound_returnsZeroSummaryWithoutFetching() {
        givenActiveProcess();
        when(configurationApi.findCriteriaById(CONFIGURATION_ID)).thenReturn(Optional.empty());

        assertThat(ingestionService.run(SEARCH_PROCESS_ID)).isEqualTo(NOTHING_INGESTED);

        verifyNoInteractions(getOnBoardClient, offerNormalizer, offerScorer, offerRepository,
                searchProcessOfferRepository);
    }

    // criteria

    @Test
    void run_remoteWorkMode_fetchesRemoteSearches() {
        givenActiveProcess();
        givenCriteria(criteriaWithWorkMode(ConfigurationWorkMode.REMOTE));
        givenFetchedJobs();

        ingestionService.run(SEARCH_PROCESS_ID);

        verify(getOnBoardClient).fetchOffers(List.of(new GetOnBoardSearch(JOB_POSITION, true, null)));
    }

    @Test
    void run_nonRemoteWorkMode_fetchesWithoutRemoteFilter() {
        givenActiveProcess();
        givenCriteria(criteriaWithWorkMode(ConfigurationWorkMode.HYBRID));
        givenFetchedJobs();

        ingestionService.run(SEARCH_PROCESS_ID);

        verify(getOnBoardClient).fetchOffers(List.of(new GetOnBoardSearch(JOB_POSITION, null, null)));
    }

    @Test
    void run_criteriaWithAllFields_scoresWithAllFieldsMapped() {
        givenActiveProcess();
        givenCriteria(new ConfigurationCriteria(JOB_POSITION, "Backend roles", "Java, Spring Boot",
                "PHP", "3-5 years", "Madrid", ConfigurationWorkMode.ONSITE));
        givenFetchedJobs(jobWithModality("https://jobs.example.com/java", "no_remote"));
        givenNewOffersGetIds();
        when(offerScorer.score(any(), any())).thenReturn(SCORE);

        ingestionService.run(SEARCH_PROCESS_ID);

        assertThat(captureScoringCriteria()).isEqualTo(new ScoringCriteria(JOB_POSITION, "Backend roles",
                "Java, Spring Boot", "PHP", "3-5 years", "Madrid", WorkMode.ONSITE));
    }

    @ParameterizedTest
    @CsvSource({"REMOTE, fully_remote", "HYBRID, hybrid", "ONSITE, no_remote"})
    void run_anyWorkMode_scoresWithOfferWorkModeOfSameName(ConfigurationWorkMode workMode, String remoteModality) {
        givenActiveProcess();
        givenCriteria(criteriaWithWorkMode(workMode));
        givenFetchedJobs(jobWithModality("https://jobs.example.com/java", remoteModality));
        givenNewOffersGetIds();
        when(offerScorer.score(any(), any())).thenReturn(SCORE);

        ingestionService.run(SEARCH_PROCESS_ID);

        assertThat(captureScoringCriteria().workMode().name()).isEqualTo(workMode.name());
    }

    @Test
    void run_nullWorkMode_scoresWithNullWorkMode() {
        givenActiveProcessWithCriteria();
        givenFetchedJobs(job("https://jobs.example.com/java"));
        givenNewOffersGetIds();
        when(offerScorer.score(any(), any())).thenReturn(SCORE);

        ingestionService.run(SEARCH_PROCESS_ID);

        assertThat(captureScoringCriteria().workMode()).isNull();
    }

    // offers

    @Test
    void run_newOffer_normalizesSavesScoresAndSavesEvaluation() {
        givenActiveProcessWithCriteria();
        GetOnBoardJob job = job("https://jobs.example.com/java");
        givenFetchedJobs(job);
        when(offerRepository.findByUrl("https://jobs.example.com/java")).thenReturn(Optional.empty());
        givenNewOffersGetIds();
        when(offerScorer.score(any(), any())).thenReturn(SCORE);

        IngestionSummary summary = ingestionService.run(SEARCH_PROCESS_ID);

        assertThat(summary).isEqualTo(new IngestionSummary(1, 1, 0, 0));
        ArgumentCaptor<Offer> normalized = ArgumentCaptor.forClass(Offer.class);
        verify(offerNormalizer).normalize(normalized.capture(), eq(jobMapper.toNormalizationHints(job)));
        Offer offer = normalized.getValue();
        assertThat(offer.getUrl()).isEqualTo("https://jobs.example.com/java");
        verify(offerRepository).save(offer);
        verify(offerScorer).score(offer, DEFAULT_SCORING_CRITERIA);
        assertThat(captureSavedEvaluation()).satisfies(evaluation -> {
            assertThat(evaluation.getId())
                    .isEqualTo(new SearchProcessOfferId(SEARCH_PROCESS_ID, offer.getId(), CONFIGURATION_ID));
            assertThat(evaluation.getScore()).isEqualTo(BigDecimal.valueOf(85));
            assertThat(evaluation.getJustification()).isEqualTo("Encaja bien con Java y Spring Boot.");
        });
    }

    @Test
    void run_existingOfferAlreadyEvaluatedForConfiguration_skipsWithoutCallingLlm() {
        givenActiveProcessWithCriteria();
        givenFetchedJobs(job("https://jobs.example.com/java"));
        Offer existing = existingOffer("https://jobs.example.com/java", 50L);
        when(offerRepository.findByUrl("https://jobs.example.com/java")).thenReturn(Optional.of(existing));
        when(searchProcessOfferRepository.findEvaluatedOfferId(SEARCH_PROCESS_ID, existing.getPublicId()))
                .thenReturn(Optional.of(50L));

        IngestionSummary summary = ingestionService.run(SEARCH_PROCESS_ID);

        assertThat(summary).isEqualTo(new IngestionSummary(1, 0, 1, 0));
        verifyNoInteractions(offerNormalizer, offerScorer);
        verify(offerRepository, never()).save(any());
        verify(searchProcessOfferRepository, never()).saveAndFlush(any());
    }

    // An evaluation keeps its score and configuration: a new configuration does not score the offer again.
    @Test
    void run_existingOfferEvaluatedUnderDifferentConfiguration_skipsWithoutCallingLlm() {
        givenActiveProcessWithCriteria();
        givenFetchedJobs(job("https://jobs.example.com/java"));
        Offer existing = existingOffer("https://jobs.example.com/java", 50L);
        when(offerRepository.findByUrl("https://jobs.example.com/java")).thenReturn(Optional.of(existing));
        // The process has evaluated the offer, under a configuration other than CONFIGURATION_ID.
        when(searchProcessOfferRepository.findEvaluatedOfferId(SEARCH_PROCESS_ID, existing.getPublicId()))
                .thenReturn(Optional.of(50L));

        IngestionSummary summary = ingestionService.run(SEARCH_PROCESS_ID);

        assertThat(summary).isEqualTo(new IngestionSummary(1, 0, 1, 0));
        verifyNoInteractions(offerNormalizer, offerScorer);
        verify(offerRepository, never()).save(any());
        verify(searchProcessOfferRepository, never()).saveAndFlush(any());
        verify(searchProcessOfferRepository, never()).existsById(any());
    }

    @Test
    void run_existingOfferNotEvaluatedForConfiguration_scoresWithoutNormalizingAgain() {
        givenActiveProcessWithCriteria();
        givenFetchedJobs(job("https://jobs.example.com/java"));
        Offer existing = existingOffer("https://jobs.example.com/java", 50L);
        when(offerRepository.findByUrl("https://jobs.example.com/java")).thenReturn(Optional.of(existing));
        when(searchProcessOfferRepository.findEvaluatedOfferId(SEARCH_PROCESS_ID, existing.getPublicId()))
                .thenReturn(Optional.empty());
        when(offerScorer.score(existing, DEFAULT_SCORING_CRITERIA)).thenReturn(SCORE);

        IngestionSummary summary = ingestionService.run(SEARCH_PROCESS_ID);

        assertThat(summary).isEqualTo(new IngestionSummary(1, 1, 0, 0));
        verifyNoInteractions(offerNormalizer);
        verify(offerRepository, never()).save(any());
        assertThat(captureSavedEvaluation().getId())
                .isEqualTo(new SearchProcessOfferId(SEARCH_PROCESS_ID, 50L, CONFIGURATION_ID));
    }

    @Test
    void run_offerWithoutPublicationDate_skipsIt() {
        givenActiveProcessWithCriteria();
        givenFetchedJobs(job("https://jobs.example.com/java", null));

        IngestionSummary summary = ingestionService.run(SEARCH_PROCESS_ID);

        assertThat(summary).isEqualTo(new IngestionSummary(1, 0, 1, 0));
        verifyNoInteractions(offerRepository, offerNormalizer, offerScorer, searchProcessOfferRepository);
    }

    @Test
    void run_maxOffersPerRunReached_doesNotProcessLaterOffers() {
        ingestionService = serviceWithMaxOffersPerRun(2);
        givenActiveProcessWithCriteria();
        givenFetchedJobs(job("https://jobs.example.com/1"), job("https://jobs.example.com/2"),
                job("https://jobs.example.com/3"));
        givenNewOffersGetIds();
        when(offerScorer.score(any(), any())).thenReturn(SCORE);

        IngestionSummary summary = ingestionService.run(SEARCH_PROCESS_ID);

        assertThat(summary).isEqualTo(new IngestionSummary(3, 2, 0, 0));
        verify(offerRepository, never()).findByUrl("https://jobs.example.com/3");
    }

    // work mode

    @Test
    void run_remoteWorkMode_discardsHybridAndOnsiteOffersWithoutStoringOrCallingLlm() {
        givenActiveProcess();
        givenCriteria(criteriaWithWorkMode(ConfigurationWorkMode.REMOTE));
        givenFetchedJobs(jobWithModality("https://jobs.example.com/hybrid", "hybrid"),
                jobWithModality("https://jobs.example.com/onsite", "no_remote"),
                jobWithModality("https://jobs.example.com/remote", "fully_remote"),
                jobWithModality("https://jobs.example.com/remote-local", "remote_local"));
        givenNewOffersGetIds();
        when(offerScorer.score(any(), any())).thenReturn(SCORE);

        IngestionSummary summary = ingestionService.run(SEARCH_PROCESS_ID);

        assertThat(summary).isEqualTo(new IngestionSummary(4, 2, 0, 0));
        verify(offerRepository, never()).findByUrl("https://jobs.example.com/hybrid");
        verify(offerRepository, never()).findByUrl("https://jobs.example.com/onsite");
        assertThat(normalizedUrls()).containsExactly("https://jobs.example.com/remote",
                "https://jobs.example.com/remote-local");
        assertThat(scoredUrls()).containsExactly("https://jobs.example.com/remote",
                "https://jobs.example.com/remote-local");
    }

    @Test
    void run_discardedOffers_doNotUseUpMaxOffersPerRun() {
        ingestionService = serviceWithMaxOffersPerRun(2);
        givenActiveProcess();
        givenCriteria(criteriaWithWorkMode(ConfigurationWorkMode.REMOTE));
        givenFetchedJobs(jobWithModality("https://jobs.example.com/hybrid-1", "hybrid"),
                jobWithModality("https://jobs.example.com/hybrid-2", "hybrid"),
                jobWithModality("https://jobs.example.com/hybrid-3", "hybrid"),
                jobWithModality("https://jobs.example.com/remote-1", "fully_remote"),
                jobWithModality("https://jobs.example.com/remote-2", "remote_local"));
        givenNewOffersGetIds();
        when(offerScorer.score(any(), any())).thenReturn(SCORE);

        IngestionSummary summary = ingestionService.run(SEARCH_PROCESS_ID);

        assertThat(summary).isEqualTo(new IngestionSummary(5, 2, 0, 0));
        assertThat(scoredUrls()).containsExactly("https://jobs.example.com/remote-1",
                "https://jobs.example.com/remote-2");
    }

    @Test
    void run_configurationWithoutWorkMode_processesOffersOfEveryWorkMode() {
        givenActiveProcessWithCriteria();
        givenFetchedJobs(jobWithModality("https://jobs.example.com/hybrid", "hybrid"),
                jobWithModality("https://jobs.example.com/onsite", "no_remote"),
                jobWithModality("https://jobs.example.com/remote", "fully_remote"),
                jobWithModality("https://jobs.example.com/unknown", null));
        givenNewOffersGetIds();
        when(offerScorer.score(any(), any())).thenReturn(SCORE);

        IngestionSummary summary = ingestionService.run(SEARCH_PROCESS_ID);

        assertThat(summary).isEqualTo(new IngestionSummary(4, 4, 0, 0));
        assertThat(scoredUrls()).containsExactly("https://jobs.example.com/hybrid", "https://jobs.example.com/onsite",
                "https://jobs.example.com/remote", "https://jobs.example.com/unknown");
    }

    @Test
    void run_normalizerFails_doesNotSaveOfferCountsFailureAndProcessesNextOffer() {
        givenActiveProcessWithCriteria();
        givenFetchedJobs(job("https://jobs.example.com/1"), job("https://jobs.example.com/2"));
        givenNewOffersGetIds();
        doThrow(new LlmClientException("Groq failed")).doNothing().when(offerNormalizer).normalize(any(), any());
        when(offerScorer.score(any(), any())).thenReturn(SCORE);

        IngestionSummary summary = ingestionService.run(SEARCH_PROCESS_ID);

        assertThat(summary).isEqualTo(new IngestionSummary(2, 1, 0, 1));
        ArgumentCaptor<Offer> saved = ArgumentCaptor.forClass(Offer.class);
        verify(offerRepository).save(saved.capture());
        assertThat(saved.getValue().getUrl()).isEqualTo("https://jobs.example.com/2");
        assertThat(captureSavedEvaluation().getId())
                .isEqualTo(new SearchProcessOfferId(SEARCH_PROCESS_ID, saved.getValue().getId(), CONFIGURATION_ID));
    }

    @Test
    void run_scorerFails_keepsOfferSavedWithoutEvaluationAndProcessesNextOffer() {
        givenActiveProcessWithCriteria();
        givenFetchedJobs(job("https://jobs.example.com/1"), job("https://jobs.example.com/2"));
        givenNewOffersGetIds();
        when(offerScorer.score(any(), any())).thenThrow(new LlmClientException("Groq failed")).thenReturn(SCORE);

        IngestionSummary summary = ingestionService.run(SEARCH_PROCESS_ID);

        assertThat(summary).isEqualTo(new IngestionSummary(2, 1, 0, 1));
        ArgumentCaptor<Offer> saved = ArgumentCaptor.forClass(Offer.class);
        verify(offerRepository, times(2)).save(saved.capture());
        assertThat(saved.getAllValues()).extracting(Offer::getUrl)
                .containsExactly("https://jobs.example.com/1", "https://jobs.example.com/2");
        Long secondOfferId = saved.getAllValues().get(1).getId();
        assertThat(captureSavedEvaluation().getId())
                .isEqualTo(new SearchProcessOfferId(SEARCH_PROCESS_ID, secondOfferId, CONFIGURATION_ID));
    }

    // unexpected failures

    @Test
    void run_jobWithoutAttributesOrLinks_countsFailureAndProcessesNextJob() {
        givenActiveProcessWithCriteria();
        givenFetchedJobs(new GetOnBoardJob("broken", null, null), job("https://jobs.example.com/2"));
        givenNewOffersGetIds();
        when(offerScorer.score(any(), any())).thenReturn(SCORE);

        IngestionSummary summary = ingestionService.run(SEARCH_PROCESS_ID);

        assertThat(summary).isEqualTo(new IngestionSummary(2, 1, 0, 1));
        ArgumentCaptor<Offer> saved = ArgumentCaptor.forClass(Offer.class);
        verify(offerRepository).save(saved.capture());
        assertThat(saved.getValue().getUrl()).isEqualTo("https://jobs.example.com/2");
        assertThat(captureSavedEvaluation().getId())
                .isEqualTo(new SearchProcessOfferId(SEARCH_PROCESS_ID, saved.getValue().getId(), CONFIGURATION_ID));
    }

    @Test
    void run_offerSaveFails_countsFailureWithoutEvaluationAndProcessesNextOffer() {
        givenActiveProcessWithCriteria();
        givenFetchedJobs(job("https://jobs.example.com/1"), job("https://jobs.example.com/2"));
        when(offerRepository.save(any(Offer.class)))
                .thenThrow(new DataIntegrityViolationException("value too long for type character varying(255)"))
                .thenAnswer(invocation -> {
                    Offer offer = invocation.getArgument(0);
                    ReflectionTestUtils.setField(offer, "id", 101L);
                    return offer;
                });
        when(offerScorer.score(any(), any())).thenReturn(SCORE);

        IngestionSummary summary = ingestionService.run(SEARCH_PROCESS_ID);

        assertThat(summary).isEqualTo(new IngestionSummary(2, 1, 0, 1));
        ArgumentCaptor<Offer> scored = ArgumentCaptor.forClass(Offer.class);
        verify(offerScorer).score(scored.capture(), any());
        assertThat(scored.getValue().getUrl()).isEqualTo("https://jobs.example.com/2");
        assertThat(captureSavedEvaluation().getId())
                .isEqualTo(new SearchProcessOfferId(SEARCH_PROCESS_ID, 101L, CONFIGURATION_ID));
    }

    @Test
    void run_evaluationSaveFails_countsFailureAndProcessesNextOffer() {
        givenActiveProcessWithCriteria();
        givenFetchedJobs(job("https://jobs.example.com/1"), job("https://jobs.example.com/2"));
        givenNewOffersGetIds();
        when(offerScorer.score(any(), any())).thenReturn(SCORE);
        when(searchProcessOfferRepository.saveAndFlush(any(SearchProcessOffer.class)))
                .thenThrow(new RuntimeException("database unavailable"))
                .thenAnswer(returnsFirstArg());

        IngestionSummary summary = ingestionService.run(SEARCH_PROCESS_ID);

        assertThat(summary).isEqualTo(new IngestionSummary(2, 1, 0, 1));
        ArgumentCaptor<Offer> saved = ArgumentCaptor.forClass(Offer.class);
        verify(offerRepository, times(2)).save(saved.capture());
        ArgumentCaptor<SearchProcessOffer> evaluations = ArgumentCaptor.forClass(SearchProcessOffer.class);
        verify(searchProcessOfferRepository, times(2)).saveAndFlush(evaluations.capture());
        assertThat(evaluations.getAllValues()).extracting(evaluation -> evaluation.getId().getOfferId())
                .containsExactly(saved.getAllValues().get(0).getId(), saved.getAllValues().get(1).getId());
    }

    // overlap guard

    // The nested run stands for a second caller (listener or periodic cycle) while the first run is fetching.
    @Test
    void run_processAlreadyRunning_returnsZeroSummaryWithoutFetchingAgain() {
        givenActiveProcessWithCriteria();
        IngestionSummary[] nestedSummary = new IngestionSummary[1];
        when(getOnBoardClient.fetchOffers(any())).thenAnswer(invocation -> {
            nestedSummary[0] = ingestionService.run(SEARCH_PROCESS_ID);
            return List.of();
        });

        ingestionService.run(SEARCH_PROCESS_ID);

        assertThat(nestedSummary[0]).isEqualTo(NOTHING_INGESTED);
        verify(getOnBoardClient).fetchOffers(any());
        verify(searchProcessApi).findCurrentStateById(SEARCH_PROCESS_ID);
    }

    @Test
    void run_afterCompletedRun_runsProcessAgain() {
        givenActiveProcessWithCriteria();
        givenFetchedJobs();

        ingestionService.run(SEARCH_PROCESS_ID);
        ingestionService.run(SEARCH_PROCESS_ID);

        verify(getOnBoardClient, times(2)).fetchOffers(any());
    }

    @Test
    void run_afterRunThatThrew_runsProcessAgain() {
        givenActiveProcessWithCriteria();
        when(getOnBoardClient.fetchOffers(any()))
                .thenThrow(new GetOnBoardClientException("Get on Board unavailable"))
                .thenReturn(List.of());

        assertThatThrownBy(() -> ingestionService.run(SEARCH_PROCESS_ID))
                .isInstanceOf(GetOnBoardClientException.class);
        ingestionService.run(SEARCH_PROCESS_ID);

        verify(getOnBoardClient, times(2)).fetchOffers(any());
    }

    // immediate ingestion limit

    @Test
    void runImmediate_userWithQuotaLeft_fetchesOffersAndConsumesQuota() {
        givenActiveProcessWithCriteria();
        givenFetchedJobs();

        ingestionService.runImmediate(SEARCH_PROCESS_ID, USER_ID);

        verify(getOnBoardClient).fetchOffers(any());
        assertThat(immediateIngestionRateLimiter.tryAcquire(USER_ID)).isFalse();
    }

    @Test
    void runImmediate_userAtLimit_returnsZeroSummaryWithoutFetching() {
        immediateIngestionRateLimiter.tryAcquire(USER_ID);
        givenActiveProcessWithCriteria();

        assertThat(ingestionService.runImmediate(SEARCH_PROCESS_ID, USER_ID)).isEqualTo(NOTHING_INGESTED);

        verifyNoInteractions(getOnBoardClient, offerNormalizer, offerScorer, offerRepository,
                searchProcessOfferRepository);
    }

    // The search already started, so it counts.
    @Test
    void runImmediate_fetchFails_consumesQuota() {
        givenActiveProcessWithCriteria();
        when(getOnBoardClient.fetchOffers(any())).thenThrow(new GetOnBoardClientException("Get on Board unavailable"));

        assertThatThrownBy(() -> ingestionService.runImmediate(SEARCH_PROCESS_ID, USER_ID))
                .isInstanceOf(GetOnBoardClientException.class);

        assertThat(immediateIngestionRateLimiter.tryAcquire(USER_ID)).isFalse();
    }

    @Test
    void runImmediate_pausedProcess_doesNotConsumeQuota() {
        when(searchProcessApi.findCurrentStateById(SEARCH_PROCESS_ID))
                .thenReturn(Optional.of(new SearchProcessCurrentState(false, CONFIGURATION_ID, null)));

        ingestionService.runImmediate(SEARCH_PROCESS_ID, USER_ID);

        assertThat(immediateIngestionRateLimiter.tryAcquire(USER_ID)).isTrue();
    }

    @Test
    void runImmediate_configurationNotFound_doesNotConsumeQuota() {
        givenActiveProcess();
        when(configurationApi.findCriteriaById(CONFIGURATION_ID)).thenReturn(Optional.empty());

        ingestionService.runImmediate(SEARCH_PROCESS_ID, USER_ID);

        assertThat(immediateIngestionRateLimiter.tryAcquire(USER_ID)).isTrue();
    }

    // The outer run stands for the periodic cycle; the nested immediate run finds the process already running.
    @Test
    void runImmediate_processAlreadyRunning_doesNotConsumeQuota() {
        givenActiveProcessWithCriteria();
        when(getOnBoardClient.fetchOffers(any())).thenAnswer(invocation -> {
            ingestionService.runImmediate(SEARCH_PROCESS_ID, USER_ID);
            return List.of();
        });

        ingestionService.run(SEARCH_PROCESS_ID);

        assertThat(immediateIngestionRateLimiter.tryAcquire(USER_ID)).isTrue();
    }

    @Test
    void run_userAtImmediateLimit_stillFetchesOffers() {
        immediateIngestionRateLimiter.tryAcquire(USER_ID);
        givenActiveProcessWithCriteria();
        givenFetchedJobs();

        ingestionService.run(SEARCH_PROCESS_ID);

        verify(getOnBoardClient).fetchOffers(any());
    }

    private GetOnBoardIngestionService serviceWithMaxOffersPerRun(int maxOffersPerRun) {
        return new GetOnBoardIngestionService(searchProcessApi, configurationApi, getOnBoardClient,
                new GetOnBoardSearchMapper(), jobMapper, offerNormalizer,
                new OfferEvaluator(offerScorer, searchProcessOfferRepository), offerRepository,
                searchProcessOfferRepository, new IngestionProperties(maxOffersPerRun, Duration.ZERO, true,
                        Duration.ofHours(6), Duration.ofMinutes(1)), immediateIngestionRateLimiter);
    }

    private void givenActiveProcess() {
        when(searchProcessApi.findCurrentStateById(SEARCH_PROCESS_ID))
                .thenReturn(Optional.of(new SearchProcessCurrentState(true, CONFIGURATION_ID, null)));
    }

    private void givenCriteria(ConfigurationCriteria criteria) {
        when(configurationApi.findCriteriaById(CONFIGURATION_ID)).thenReturn(Optional.of(criteria));
    }

    private void givenActiveProcessWithCriteria() {
        givenActiveProcess();
        givenCriteria(criteriaWithWorkMode(null));
    }

    private void givenFetchedJobs(GetOnBoardJob... jobs) {
        when(getOnBoardClient.fetchOffers(any())).thenReturn(List.of(jobs));
    }

    // The offer's id is generated by the database, so the mocked save assigns one.
    private void givenNewOffersGetIds() {
        when(offerRepository.save(any(Offer.class))).thenAnswer(invocation -> {
            Offer offer = invocation.getArgument(0);
            ReflectionTestUtils.setField(offer, "id", nextOfferId.getAndIncrement());
            return offer;
        });
    }

    private void verifyNothingCalledAfterProcessLookup() {
        verifyNoInteractions(configurationApi, getOnBoardClient, offerNormalizer, offerScorer, offerRepository,
                searchProcessOfferRepository);
    }

    private ScoringCriteria captureScoringCriteria() {
        ArgumentCaptor<ScoringCriteria> captor = ArgumentCaptor.forClass(ScoringCriteria.class);
        verify(offerScorer).score(any(), captor.capture());
        return captor.getValue();
    }

    private List<String> normalizedUrls() {
        ArgumentCaptor<Offer> captor = ArgumentCaptor.forClass(Offer.class);
        verify(offerNormalizer, atLeastOnce()).normalize(captor.capture(), any());
        return captor.getAllValues().stream().map(Offer::getUrl).toList();
    }

    private List<String> scoredUrls() {
        ArgumentCaptor<Offer> captor = ArgumentCaptor.forClass(Offer.class);
        verify(offerScorer, atLeastOnce()).score(captor.capture(), any());
        return captor.getAllValues().stream().map(Offer::getUrl).toList();
    }

    private SearchProcessOffer captureSavedEvaluation() {
        ArgumentCaptor<SearchProcessOffer> captor = ArgumentCaptor.forClass(SearchProcessOffer.class);
        verify(searchProcessOfferRepository).saveAndFlush(captor.capture());
        return captor.getValue();
    }

    private Offer existingOffer(String url, long id) {
        Offer offer = jobMapper.toOffer(job(url));
        offer.completeNormalization("3-5 years", "Madrid");
        ReflectionTestUtils.setField(offer, "id", id);
        return offer;
    }

    private static ConfigurationCriteria criteriaWithWorkMode(ConfigurationWorkMode workMode) {
        return new ConfigurationCriteria(JOB_POSITION, null, null, null, null, null, workMode);
    }

    private static GetOnBoardJob job(String url) {
        return job(url, PUBLISHED_AT);
    }

    private static GetOnBoardJob job(String url, Long publishedAt) {
        return job(url, publishedAt, "fully_remote");
    }

    private static GetOnBoardJob jobWithModality(String url, String remoteModality) {
        return job(url, PUBLISHED_AT, remoteModality);
    }

    private static GetOnBoardJob job(String url, Long publishedAt, String remoteModality) {
        return new GetOnBoardJob(url,
                new GetOnBoardJob.Attributes("Desarrollador Java", "<p>Buscamos un desarrollador Java.</p>",
                        null, null, null, null, remoteModality, List.of("Chile"), publishedAt, null, null, null,
                        null, null),
                new GetOnBoardJob.Links(url));
    }
}
