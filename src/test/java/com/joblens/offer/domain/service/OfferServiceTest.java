package com.joblens.offer.domain.service;

import com.joblens.authentication.api.AuthenticatedUser;
import com.joblens.configuration.api.ConfigurationApi;
import com.joblens.configuration.api.ConfigurationCriteria;
import com.joblens.configuration.api.ConfigurationReference;
import com.joblens.configuration.api.ConfigurationWorkMode;
import com.joblens.infrastructure.llm.LlmClientException;
import com.joblens.infrastructure.web.PageResponse;
import com.joblens.offer.domain.entity.Offer;
import com.joblens.offer.domain.entity.SearchProcessOffer;
import com.joblens.offer.domain.entity.WorkMode;
import com.joblens.offer.domain.exception.EvaluationAlreadyExistsException;
import com.joblens.offer.domain.exception.EvaluationLimitExceededException;
import com.joblens.offer.domain.exception.EvaluationUnavailableException;
import com.joblens.offer.domain.exception.OfferNotFoundException;
import com.joblens.offer.domain.exception.SearchProcessForOfferNotFoundException;
import com.joblens.offer.domain.exception.SearchProcessWithoutConfigurationException;
import com.joblens.offer.domain.repository.SearchProcessOfferRepository;
import com.joblens.offer.domain.repository.SearchProcessOfferRow;
import com.joblens.offer.domain.scoring.OfferScore;
import com.joblens.offer.domain.scoring.OfferScorer;
import com.joblens.offer.domain.scoring.ScoringCriteria;
import com.joblens.offer.infrastructure.EvaluationLimitProperties;
import com.joblens.offer.web.dto.response.OfferDetailResponse;
import com.joblens.offer.web.dto.response.OfferEvaluationResponse;
import com.joblens.offer.web.dto.response.OfferSummaryResponse;
import com.joblens.searchprocess.api.SearchProcessApi;
import com.joblens.searchprocess.api.SearchProcessCurrentState;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OfferServiceTest {

    private static final long USER_ID = 42L;
    private static final long SEARCH_PROCESS_ID = 7L;
    private static final long OFFER_ID = 11L;
    private static final AuthenticatedUser AUTHENTICATED_USER = new AuthenticatedUser(USER_ID, UUID.randomUUID());
    private static final UUID SEARCH_PROCESS_PUBLIC_ID = UUID.randomUUID();
    private static final String TECHNOLOGIES = "Java, Spring Boot, PostgreSQL";
    private static final String EXPERIENCE = "3-5 years";
    private static final String LOCATION = "Madrid";
    private static final String JOB_PLATFORM = "LinkedIn";
    private static final String ADVERTISER = "Acme";
    private static final Instant PUBLICATION_DATE = Instant.parse("2026-01-05T08:00:00Z");
    private static final Instant RECEIVED_AT = Instant.parse("2026-01-15T10:00:00Z");
    private static final ConfigurationReference JAVA_CONFIGURATION =
            new ConfigurationReference(3L, UUID.randomUUID(), "Java Madrid");
    private static final ConfigurationReference KOTLIN_CONFIGURATION =
            new ConfigurationReference(4L, UUID.randomUUID(), "Kotlin Madrid");
    private static final OfferSort DEFAULT_SORT = new OfferSort(OfferSort.Field.RECEIVED_AT, Sort.Direction.DESC);
    private static final UUID OFFER_PUBLIC_ID = UUID.randomUUID();
    private static final Instant EVALUATED_AT = Instant.parse("2026-02-01T09:00:00Z");
    private static final ConfigurationCriteria CRITERIA = new ConfigurationCriteria("Java developer", "Backend roles",
            TECHNOLOGIES, "PHP", EXPERIENCE, LOCATION, ConfigurationWorkMode.REMOTE);
    private static final ScoringCriteria SCORING_CRITERIA = new ScoringCriteria("Java developer", "Backend roles",
            TECHNOLOGIES, "PHP", EXPERIENCE, LOCATION, WorkMode.REMOTE);
    private static final int PAGE = 0;
    private static final int SIZE = 20;
    private static final Pageable DEFAULT_PAGEABLE = PageRequest.of(PAGE, SIZE, DEFAULT_SORT.toSort());

    @Mock
    private SearchProcessOfferRepository searchProcessOfferRepository;

    @Mock
    private SearchProcessApi searchProcessApi;

    @Mock
    private ConfigurationApi configurationApi;

    @Mock
    private OfferScorer offerScorer;

    private EvaluationRateLimiter evaluationRateLimiter;

    private OfferService offerService;

    // A limit of one makes a single recorded attempt observable: the next acquire throws.
    @BeforeEach
    void setUp() {
        evaluationRateLimiter = new EvaluationRateLimiter(new EvaluationLimitProperties(1),
                Clock.fixed(EVALUATED_AT, ZoneOffset.UTC));
        offerService = new OfferService(searchProcessOfferRepository, searchProcessApi, configurationApi,
                new OfferMapperImpl(), new OfferEvaluator(offerScorer, searchProcessOfferRepository),
                evaluationRateLimiter);
    }

    // list

    @Test
    void list_severalOffers_returnsResponsesInRepositoryOrder() {
        givenOwnProcess();
        SearchProcessOfferRow newest = row("Java developer", 11L, 3L, new BigDecimal("90.00"), RECEIVED_AT);
        SearchProcessOfferRow oldest = row("Kotlin developer", 12L, 3L, new BigDecimal("60.00"),
                Instant.parse("2026-01-10T08:00:00Z"));
        when(searchProcessOfferRepository.findLatestBySearchProcessId(SEARCH_PROCESS_ID, null, DEFAULT_PAGEABLE))
                .thenReturn(page(newest, oldest));
        when(configurationApi.findReferencesByIds(any())).thenReturn(Map.of(3L, JAVA_CONFIGURATION));

        List<OfferSummaryResponse> responses =
                offerService.list(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID, null, DEFAULT_SORT, PAGE, SIZE)
                        .content();

        assertThat(responses).containsExactly(
                new OfferSummaryResponse(newest.offer().getPublicId(), "Java developer", TECHNOLOGIES, EXPERIENCE,
                        LOCATION, WorkMode.REMOTE, JOB_PLATFORM, ADVERTISER, PUBLICATION_DATE, RECEIVED_AT,
                        new BigDecimal("90.00"), "Justification for 90.00", true, JAVA_CONFIGURATION.publicId(),
                        "Java Madrid", false),
                new OfferSummaryResponse(oldest.offer().getPublicId(), "Kotlin developer", TECHNOLOGIES, EXPERIENCE,
                        LOCATION, WorkMode.REMOTE, JOB_PLATFORM, ADVERTISER, PUBLICATION_DATE,
                        Instant.parse("2026-01-10T08:00:00Z"), new BigDecimal("60.00"), "Justification for 60.00", true,
                        JAVA_CONFIGURATION.publicId(), "Java Madrid", false));
    }

    @Test
    @SuppressWarnings("unchecked")
    void list_offersFromSeveralConfigurations_looksUpDistinctIdsOnceAndMapsEachRowToItsConfiguration() {
        givenOwnProcess();
        SearchProcessOfferRow java = row("Java developer", 11L, 3L, new BigDecimal("90.00"), RECEIVED_AT);
        SearchProcessOfferRow kotlin = row("Kotlin developer", 12L, 4L, new BigDecimal("70.00"), RECEIVED_AT);
        SearchProcessOfferRow spring = row("Spring developer", 13L, 3L, new BigDecimal("60.00"), RECEIVED_AT);
        when(searchProcessOfferRepository.findLatestBySearchProcessId(SEARCH_PROCESS_ID, null, DEFAULT_PAGEABLE))
                .thenReturn(page(java, kotlin, spring));
        when(configurationApi.findReferencesByIds(any()))
                .thenReturn(Map.of(3L, JAVA_CONFIGURATION, 4L, KOTLIN_CONFIGURATION));

        List<OfferSummaryResponse> responses =
                offerService.list(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID, null, DEFAULT_SORT, PAGE, SIZE)
                        .content();

        // A single verify with a captor fails if the api is called more than once (for example, once per row).
        ArgumentCaptor<Collection<Long>> captor = ArgumentCaptor.forClass(Collection.class);
        verify(configurationApi).findReferencesByIds(captor.capture());
        assertThat(captor.getValue()).containsExactlyInAnyOrder(3L, 4L);
        assertThat(responses)
                .extracting(OfferSummaryResponse::title, OfferSummaryResponse::configurationPublicId,
                        OfferSummaryResponse::configurationName)
                .containsExactly(
                        tuple("Java developer", JAVA_CONFIGURATION.publicId(), "Java Madrid"),
                        tuple("Kotlin developer", KOTLIN_CONFIGURATION.publicId(), "Kotlin Madrid"),
                        tuple("Spring developer", JAVA_CONFIGURATION.publicId(), "Java Madrid"));
    }

    @Test
    void list_configurationReferenceMissing_leavesConfigurationFieldsNull() {
        givenOwnProcess();
        SearchProcessOfferRow row = row("Java developer", 11L, 3L, new BigDecimal("90.00"), RECEIVED_AT);
        when(searchProcessOfferRepository.findLatestBySearchProcessId(SEARCH_PROCESS_ID, null, DEFAULT_PAGEABLE))
                .thenReturn(page(row));
        when(configurationApi.findReferencesByIds(any())).thenReturn(Map.of());

        assertThat(offerService.list(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID, null, DEFAULT_SORT, PAGE, SIZE)
                .content())
                .singleElement()
                .extracting(OfferSummaryResponse::configurationPublicId, OfferSummaryResponse::configurationName)
                .containsOnlyNulls();
    }

    @Test
    void list_noOffers_returnsEmptyList() {
        givenOwnProcess();
        when(searchProcessOfferRepository.findLatestBySearchProcessId(SEARCH_PROCESS_ID, null, DEFAULT_PAGEABLE))
                .thenReturn(page());

        assertThat(offerService.list(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID, null, DEFAULT_SORT, PAGE, SIZE)
                .content()).isEmpty();
    }

    @Test
    void list_rowsWithDifferentFavouriteFlags_mapsFavouriteOfEachRow() {
        givenOwnProcess();
        SearchProcessOfferRow java = favourite(row("Java developer", 11L, 3L, new BigDecimal("90.00"), RECEIVED_AT));
        SearchProcessOfferRow kotlin = row("Kotlin developer", 12L, 3L, new BigDecimal("70.00"), RECEIVED_AT);
        when(searchProcessOfferRepository.findLatestBySearchProcessId(SEARCH_PROCESS_ID, null, DEFAULT_PAGEABLE))
                .thenReturn(page(java, kotlin));

        assertThat(offerService.list(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID, null, DEFAULT_SORT, PAGE, SIZE)
                .content())
                .extracting(OfferSummaryResponse::title, OfferSummaryResponse::favourite)
                .containsExactly(tuple("Java developer", true), tuple("Kotlin developer", false));
    }

    // Strict stubs fail if the filter reaches the repository with any other value.
    @Test
    void list_trueFavouriteFilter_passesFilterToRepository() {
        givenOwnProcess();
        SearchProcessOfferRow java = favourite(row("Java developer", 11L, 3L, new BigDecimal("90.00"), RECEIVED_AT));
        when(searchProcessOfferRepository.findLatestBySearchProcessId(SEARCH_PROCESS_ID, true, DEFAULT_PAGEABLE))
                .thenReturn(page(java));

        assertThat(offerService.list(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID, true, DEFAULT_SORT, PAGE, SIZE)
                .content())
                .extracting(OfferSummaryResponse::title, OfferSummaryResponse::favourite)
                .containsExactly(tuple("Java developer", true));
    }

    @Test
    void list_falseFavouriteFilter_passesFilterToRepository() {
        givenOwnProcess();
        SearchProcessOfferRow kotlin = row("Kotlin developer", 12L, 3L, new BigDecimal("70.00"), RECEIVED_AT);
        when(searchProcessOfferRepository.findLatestBySearchProcessId(SEARCH_PROCESS_ID, false, DEFAULT_PAGEABLE))
                .thenReturn(page(kotlin));

        assertThat(offerService.list(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID, false, DEFAULT_SORT, PAGE, SIZE)
                .content())
                .extracting(OfferSummaryResponse::title, OfferSummaryResponse::favourite)
                .containsExactly(tuple("Kotlin developer", false));
    }

    @Test
    void list_defaultSort_passesReceivedAtDescWithOfferIdTieBreakerToRepository() {
        givenOwnProcess();
        when(searchProcessOfferRepository.findLatestBySearchProcessId(eq(SEARCH_PROCESS_ID), isNull(), any()))
                .thenReturn(page());

        offerService.list(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID, null, DEFAULT_SORT, PAGE, SIZE);

        assertThat(sortPassedToRepository())
                .isEqualTo(Sort.by(Sort.Order.desc("spo.createdAt"), Sort.Order.desc("o.id")));
    }

    @Test
    void list_scoreAscSort_passesScoreAscWithDescTieBreakersToRepository() {
        givenOwnProcess();
        when(searchProcessOfferRepository.findLatestBySearchProcessId(eq(SEARCH_PROCESS_ID), isNull(), any()))
                .thenReturn(page());

        offerService.list(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID, null,
                new OfferSort(OfferSort.Field.SCORE, Sort.Direction.ASC), PAGE, SIZE);

        assertThat(sortPassedToRepository()).isEqualTo(Sort.by(Sort.Order.asc("spo.score"),
                Sort.Order.desc("spo.createdAt"), Sort.Order.desc("o.id")));
    }

    @Test
    void list_pageAndSize_passesPageRequestWithPageSizeAndSortToRepository() {
        givenOwnProcess();
        when(searchProcessOfferRepository.findLatestBySearchProcessId(eq(SEARCH_PROCESS_ID), isNull(), any()))
                .thenReturn(page());

        offerService.list(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID, null,
                new OfferSort(OfferSort.Field.SCORE, Sort.Direction.ASC), 3, 15);

        Pageable pageable = pageablePassedToRepository();
        assertThat(pageable.getPageNumber()).isEqualTo(3);
        assertThat(pageable.getPageSize()).isEqualTo(15);
        assertThat(pageable.getSort()).isEqualTo(Sort.by(Sort.Order.asc("spo.score"),
                Sort.Order.desc("spo.createdAt"), Sort.Order.desc("o.id")));
    }

    @Test
    void list_pageOfRows_returnsPageMetadataAndMappedContent() {
        givenOwnProcess();
        Pageable secondPage = PageRequest.of(1, 2, DEFAULT_SORT.toSort());
        SearchProcessOfferRow java = row("Java developer", 11L, 3L, new BigDecimal("90.00"), RECEIVED_AT);
        SearchProcessOfferRow kotlin = row("Kotlin developer", 12L, 3L, new BigDecimal("70.00"), RECEIVED_AT);
        when(searchProcessOfferRepository.findLatestBySearchProcessId(SEARCH_PROCESS_ID, null, secondPage))
                .thenReturn(new PageImpl<>(List.of(java, kotlin), secondPage, 5));
        when(configurationApi.findReferencesByIds(any())).thenReturn(Map.of(3L, JAVA_CONFIGURATION));

        PageResponse<OfferSummaryResponse> response =
                offerService.list(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID, null, DEFAULT_SORT, 1, 2);

        assertThat(response.page()).isEqualTo(1);
        assertThat(response.size()).isEqualTo(2);
        assertThat(response.totalElements()).isEqualTo(5);
        assertThat(response.totalPages()).isEqualTo(3);
        assertThat(response.content())
                .extracting(OfferSummaryResponse::title, OfferSummaryResponse::configurationName)
                .containsExactly(tuple("Java developer", "Java Madrid"), tuple("Kotlin developer", "Java Madrid"));
    }

    // The page holds 2 of 5 offers; the lookup must use only the configurations of those 2 rows, in one call.
    @Test
    @SuppressWarnings("unchecked")
    void list_pageOfRows_looksUpConfigurationsOfPageRowsOnceAndMapsEachRowToItsConfiguration() {
        givenOwnProcess();
        Pageable secondPage = PageRequest.of(1, 2, DEFAULT_SORT.toSort());
        SearchProcessOfferRow java = row("Java developer", 11L, 3L, new BigDecimal("90.00"), RECEIVED_AT);
        SearchProcessOfferRow kotlin = row("Kotlin developer", 12L, 4L, new BigDecimal("70.00"), RECEIVED_AT);
        when(searchProcessOfferRepository.findLatestBySearchProcessId(SEARCH_PROCESS_ID, null, secondPage))
                .thenReturn(new PageImpl<>(List.of(java, kotlin), secondPage, 5));
        when(configurationApi.findReferencesByIds(any()))
                .thenReturn(Map.of(3L, JAVA_CONFIGURATION, 4L, KOTLIN_CONFIGURATION));

        PageResponse<OfferSummaryResponse> response =
                offerService.list(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID, null, DEFAULT_SORT, 1, 2);

        ArgumentCaptor<Collection<Long>> captor = ArgumentCaptor.forClass(Collection.class);
        verify(configurationApi).findReferencesByIds(captor.capture());
        assertThat(captor.getValue()).containsExactlyInAnyOrder(3L, 4L);
        assertThat(response.content())
                .extracting(OfferSummaryResponse::title, OfferSummaryResponse::configurationPublicId)
                .containsExactly(
                        tuple("Java developer", JAVA_CONFIGURATION.publicId()),
                        tuple("Kotlin developer", KOTLIN_CONFIGURATION.publicId()));
    }

    // Also covers another user's process: the lookup is scoped to the authenticated user's id.
    @Test
    void list_processNotFoundForUser_throwsSearchProcessForOfferNotFoundException() {
        givenProcessNotFound();

        assertThatThrownBy(() -> offerService.list(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID, null, DEFAULT_SORT,
                PAGE, SIZE))
                .isInstanceOf(SearchProcessForOfferNotFoundException.class);
        verifyNoInteractions(searchProcessOfferRepository);
    }

    // get

    @Test
    void get_offerWithSeveralEvaluations_returnsCurrentEvaluationAndHistoryNewestFirst() {
        givenOwnProcess();
        Offer offer = newOffer("Java developer", OFFER_ID);
        SearchProcessOfferRow current = row(offer, OFFER_ID, 4L, new BigDecimal("90.00"), RECEIVED_AT);
        SearchProcessOfferRow older = row(offer, OFFER_ID, 3L, new BigDecimal("60.00"),
                Instant.parse("2026-01-10T08:00:00Z"));
        givenEvaluations(current, older);
        when(configurationApi.findReferencesByIds(any()))
                .thenReturn(Map.of(3L, JAVA_CONFIGURATION, 4L, KOTLIN_CONFIGURATION));

        OfferDetailResponse response = offerService.get(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID,
                offer.getPublicId());

        assertThat(response).isEqualTo(new OfferDetailResponse(offer.getPublicId(), "Java developer", "Description",
                "https://jobs.example.com/" + OFFER_ID, TECHNOLOGIES, EXPERIENCE, LOCATION, WorkMode.REMOTE,
                JOB_PLATFORM, ADVERTISER, PUBLICATION_DATE, RECEIVED_AT, new BigDecimal("90.00"),
                "Justification for 90.00", KOTLIN_CONFIGURATION.publicId(), "Kotlin Madrid", false, List.of(
                        new OfferEvaluationResponse(KOTLIN_CONFIGURATION.publicId(), "Kotlin Madrid",
                                new BigDecimal("90.00"), "Justification for 90.00", RECEIVED_AT),
                        new OfferEvaluationResponse(JAVA_CONFIGURATION.publicId(), "Java Madrid",
                                new BigDecimal("60.00"), "Justification for 60.00",
                                Instant.parse("2026-01-10T08:00:00Z")))));
    }

    @Test
    void get_unreadEvaluations_marksOnlyCurrentEvaluationAsRead() {
        givenOwnProcess();
        Offer offer = newOffer("Java developer", OFFER_ID);
        SearchProcessOfferRow current = row(offer, OFFER_ID, 4L, new BigDecimal("90.00"), RECEIVED_AT);
        SearchProcessOfferRow older = row(offer, OFFER_ID, 3L, new BigDecimal("60.00"),
                Instant.parse("2026-01-10T08:00:00Z"));
        givenEvaluations(current, older);

        offerService.get(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID, offer.getPublicId());

        assertThat(current.searchProcessOffer().isUnread()).isFalse();
        assertThat(older.searchProcessOffer().isUnread()).isTrue();
    }

    @Test
    void get_currentEvaluationAlreadyRead_staysRead() {
        givenOwnProcess();
        Offer offer = newOffer("Java developer", OFFER_ID);
        SearchProcessOfferRow current = row(offer, OFFER_ID, 4L, new BigDecimal("90.00"), RECEIVED_AT);
        ReflectionTestUtils.setField(current.searchProcessOffer(), "unread", false);
        givenEvaluations(current);

        offerService.get(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID, offer.getPublicId());

        assertThat(current.searchProcessOffer().isUnread()).isFalse();
    }

    @Test
    @SuppressWarnings("unchecked")
    void get_evaluationsFromSeveralConfigurations_looksUpDistinctIdsOnce() {
        givenOwnProcess();
        Offer offer = newOffer("Java developer", OFFER_ID);
        givenEvaluations(
                row(offer, OFFER_ID, 4L, new BigDecimal("90.00"), RECEIVED_AT),
                row(offer, OFFER_ID, 3L, new BigDecimal("70.00"), Instant.parse("2026-01-12T08:00:00Z")),
                row(offer, OFFER_ID, 5L, new BigDecimal("60.00"), Instant.parse("2026-01-10T08:00:00Z")));

        offerService.get(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID, offer.getPublicId());

        // A single verify with a captor fails if the api is called more than once (for example, once per row).
        ArgumentCaptor<Collection<Long>> captor = ArgumentCaptor.forClass(Collection.class);
        verify(configurationApi).findReferencesByIds(captor.capture());
        assertThat(captor.getValue()).containsExactlyInAnyOrder(3L, 4L, 5L);
    }

    @Test
    void get_favouriteOffer_returnsFavouriteFromCurrentRowAndMarksItAsRead() {
        givenOwnProcess();
        Offer offer = newOffer("Java developer", OFFER_ID);
        SearchProcessOfferRow current = favourite(row(offer, OFFER_ID, 4L, new BigDecimal("90.00"), RECEIVED_AT));
        givenEvaluations(current);

        OfferDetailResponse response = offerService.get(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID,
                offer.getPublicId());

        assertThat(response.favourite()).isTrue();
        assertThat(current.searchProcessOffer().isUnread()).isFalse();
    }

    @Test
    void get_notFavouriteOffer_returnsFavouriteFalse() {
        givenOwnProcess();
        Offer offer = newOffer("Java developer", OFFER_ID);
        givenEvaluations(row(offer, OFFER_ID, 4L, new BigDecimal("90.00"), RECEIVED_AT));

        OfferDetailResponse response = offerService.get(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID,
                offer.getPublicId());

        assertThat(response.favourite()).isFalse();
    }

    // Also covers an offer of another process: the lookup is scoped to the search process's id.
    @Test
    void get_offerNotFoundForProcess_throwsOfferNotFoundException() {
        givenOwnProcess();
        UUID offerPublicId = UUID.randomUUID();
        when(searchProcessOfferRepository.findAllBySearchProcessIdAndOfferPublicIdOrderByCreatedAtDesc(
                SEARCH_PROCESS_ID, offerPublicId))
                .thenReturn(List.of());

        assertThatThrownBy(() -> offerService.get(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID, offerPublicId))
                .isInstanceOf(OfferNotFoundException.class);
    }

    // Also covers another user's process: the lookup is scoped to the authenticated user's id.
    @Test
    void get_processNotFoundForUser_throwsSearchProcessForOfferNotFoundException() {
        givenProcessNotFound();

        assertThatThrownBy(() -> offerService.get(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID, UUID.randomUUID()))
                .isInstanceOf(SearchProcessForOfferNotFoundException.class);
        verifyNoInteractions(searchProcessOfferRepository);
    }

    // evaluate

    // Strict stubs fail if the scorer gets another offer or criteria, so the stub also checks what is scored.
    @Test
    void evaluate_offerEvaluatedWithOtherConfiguration_savesNewEvaluationWithCurrentConfigurationAndReturnsIt() {
        givenOwnProcess();
        givenCurrentConfiguration(true, JAVA_CONFIGURATION.id());
        SearchProcessOfferRow evaluated = evaluatedOffer(KOTLIN_CONFIGURATION.id());
        givenEvaluations(evaluated);
        givenCurrentCriteria();
        when(offerScorer.score(evaluated.offer(), SCORING_CRITERIA)).thenReturn(new OfferScore(88, "Encaja con Java."));
        givenSaveSetsCreatedAt();

        OfferEvaluationResponse response = offerService.evaluate(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID,
                evaluated.offer().getPublicId());

        SearchProcessOffer saved = captureSavedEvaluation();
        assertThat(saved.getId().getSearchProcessId()).isEqualTo(SEARCH_PROCESS_ID);
        assertThat(saved.getId().getOfferId()).isEqualTo(OFFER_ID);
        assertThat(saved.getId().getConfigurationId()).isEqualTo(JAVA_CONFIGURATION.id());
        assertThat(saved.getScore()).isEqualTo(BigDecimal.valueOf(88));
        assertThat(saved.getJustification()).isEqualTo("Encaja con Java.");
        assertThat(saved.isUnread()).isTrue();
        assertThat(response).isEqualTo(new OfferEvaluationResponse(JAVA_CONFIGURATION.publicId(), "Java Madrid",
                BigDecimal.valueOf(88), "Encaja con Java.", EVALUATED_AT));
    }

    @Test
    void evaluate_pausedProcess_savesNewEvaluation() {
        givenOwnProcess();
        givenCurrentConfiguration(false, JAVA_CONFIGURATION.id());
        SearchProcessOfferRow evaluated = evaluatedOffer(KOTLIN_CONFIGURATION.id());
        givenEvaluations(evaluated);
        givenCurrentCriteria();
        when(offerScorer.score(evaluated.offer(), SCORING_CRITERIA)).thenReturn(new OfferScore(88, "Encaja con Java."));
        givenSaveSetsCreatedAt();

        offerService.evaluate(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID, evaluated.offer().getPublicId());

        assertThat(captureSavedEvaluation().getId().getConfigurationId()).isEqualTo(JAVA_CONFIGURATION.id());
    }

    // The matching evaluation is not the newest one, so the check must look at every evaluation of the offer.
    @Test
    void evaluate_offerAlreadyEvaluatedWithCurrentConfiguration_throwsEvaluationAlreadyExistsWithoutScoring() {
        givenOwnProcess();
        givenCurrentConfiguration(true, JAVA_CONFIGURATION.id());
        Offer offer = offerWithId();
        givenEvaluations(row(offer, OFFER_ID, KOTLIN_CONFIGURATION.id(), new BigDecimal("70.00"), RECEIVED_AT),
                row(offer, OFFER_ID, JAVA_CONFIGURATION.id(), new BigDecimal("90.00"),
                        Instant.parse("2026-01-10T08:00:00Z")));

        assertThatThrownBy(() -> offerService.evaluate(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID,
                offer.getPublicId()))
                .isInstanceOf(EvaluationAlreadyExistsException.class);
        verifyNoInteractions(offerScorer);
        verify(searchProcessOfferRepository, never()).saveAndFlush(any());
    }

    @Test
    void evaluate_llmCallFails_throwsEvaluationUnavailableAndSavesNothing() {
        givenOwnProcess();
        givenCurrentConfiguration(true, JAVA_CONFIGURATION.id());
        SearchProcessOfferRow evaluated = evaluatedOffer(KOTLIN_CONFIGURATION.id());
        givenEvaluations(evaluated);
        givenCurrentCriteria();
        when(offerScorer.score(evaluated.offer(), SCORING_CRITERIA))
                .thenThrow(new LlmClientException("Groq returned HTTP 503"));

        assertThatThrownBy(() -> offerService.evaluate(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID,
                evaluated.offer().getPublicId()))
                .isInstanceOf(EvaluationUnavailableException.class);
        verify(searchProcessOfferRepository, never()).saveAndFlush(any());
    }

    @Test
    void evaluate_userAtEvaluationLimit_throwsEvaluationLimitExceededWithoutScoring() {
        evaluationRateLimiter.acquire(USER_ID);
        givenOwnProcess();
        givenCurrentConfiguration(true, JAVA_CONFIGURATION.id());
        SearchProcessOfferRow evaluated = evaluatedOffer(KOTLIN_CONFIGURATION.id());
        givenEvaluations(evaluated);
        givenCurrentCriteria();

        assertThatThrownBy(() -> offerService.evaluate(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID,
                evaluated.offer().getPublicId()))
                .isInstanceOf(EvaluationLimitExceededException.class);
        verifyNoInteractions(offerScorer);
        verify(searchProcessOfferRepository, never()).saveAndFlush(any());
    }

    // The quota may already be spent when Groq fails, so the attempt counts.
    @Test
    void evaluate_llmCallFails_consumesEvaluationQuota() {
        givenOwnProcess();
        givenCurrentConfiguration(true, JAVA_CONFIGURATION.id());
        SearchProcessOfferRow evaluated = evaluatedOffer(KOTLIN_CONFIGURATION.id());
        givenEvaluations(evaluated);
        givenCurrentCriteria();
        when(offerScorer.score(evaluated.offer(), SCORING_CRITERIA))
                .thenThrow(new LlmClientException("Groq returned HTTP 503"));
        assertThatThrownBy(() -> offerService.evaluate(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID,
                evaluated.offer().getPublicId()))
                .isInstanceOf(EvaluationUnavailableException.class);

        assertThatThrownBy(() -> evaluationRateLimiter.acquire(USER_ID))
                .isInstanceOf(EvaluationLimitExceededException.class);
    }

    @Test
    void evaluate_offerAlreadyEvaluatedWithCurrentConfiguration_doesNotConsumeEvaluationQuota() {
        givenOwnProcess();
        givenCurrentConfiguration(true, JAVA_CONFIGURATION.id());
        SearchProcessOfferRow evaluated = evaluatedOffer(JAVA_CONFIGURATION.id());
        givenEvaluations(evaluated);
        assertThatThrownBy(() -> offerService.evaluate(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID,
                evaluated.offer().getPublicId()))
                .isInstanceOf(EvaluationAlreadyExistsException.class);

        assertThatCode(() -> evaluationRateLimiter.acquire(USER_ID)).doesNotThrowAnyException();
    }

    @Test
    void evaluate_offerNotFoundForProcess_doesNotConsumeEvaluationQuota() {
        givenOwnProcess();
        givenCurrentConfiguration(true, JAVA_CONFIGURATION.id());
        UUID offerPublicId = UUID.randomUUID();
        when(searchProcessOfferRepository.findAllBySearchProcessIdAndOfferPublicIdOrderByCreatedAtDesc(
                SEARCH_PROCESS_ID, offerPublicId))
                .thenReturn(List.of());
        assertThatThrownBy(() -> offerService.evaluate(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID, offerPublicId))
                .isInstanceOf(OfferNotFoundException.class);

        assertThatCode(() -> evaluationRateLimiter.acquire(USER_ID)).doesNotThrowAnyException();
    }

    @Test
    void evaluate_processNotFoundForUser_doesNotConsumeEvaluationQuota() {
        givenProcessNotFound();
        assertThatThrownBy(() -> offerService.evaluate(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID,
                UUID.randomUUID()))
                .isInstanceOf(SearchProcessForOfferNotFoundException.class);

        assertThatCode(() -> evaluationRateLimiter.acquire(USER_ID)).doesNotThrowAnyException();
    }

    // Another request saved the same key during the LLM call. The SQLException is nested as Hibernate nests it.
    @Test
    void evaluate_uniqueViolationOnSave_throwsEvaluationAlreadyExistsException() {
        givenEvaluationSaveFails(integrityViolation("23505"));

        assertThatThrownBy(this::evaluateGivenOffer).isInstanceOf(EvaluationAlreadyExistsException.class);
    }

    // For example a foreign key violation when the process was deleted during the LLM call.
    @Test
    void evaluate_otherIntegrityViolationOnSave_rethrowsItUnchanged() {
        DataIntegrityViolationException violation = integrityViolation("23503");
        givenEvaluationSaveFails(violation);

        assertThatThrownBy(this::evaluateGivenOffer).isSameAs(violation);
    }

    @Test
    void evaluate_offerNotFoundForProcess_throwsOfferNotFoundException() {
        givenOwnProcess();
        givenCurrentConfiguration(true, JAVA_CONFIGURATION.id());
        UUID offerPublicId = UUID.randomUUID();
        when(searchProcessOfferRepository.findAllBySearchProcessIdAndOfferPublicIdOrderByCreatedAtDesc(
                SEARCH_PROCESS_ID, offerPublicId))
                .thenReturn(List.of());

        assertThatThrownBy(() -> offerService.evaluate(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID, offerPublicId))
                .isInstanceOf(OfferNotFoundException.class);
        verifyNoInteractions(offerScorer);
    }

    @Test
    void evaluate_processWithoutConfiguration_throwsSearchProcessWithoutConfigurationException() {
        givenOwnProcess();
        givenCurrentConfiguration(true, null);

        assertThatThrownBy(() -> offerService.evaluate(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID,
                UUID.randomUUID()))
                .isInstanceOf(SearchProcessWithoutConfigurationException.class);
        verifyNoInteractions(searchProcessOfferRepository, offerScorer);
    }

    @Test
    void evaluate_processDeletedAfterOwnershipCheck_throwsSearchProcessForOfferNotFoundException() {
        givenOwnProcess();
        when(searchProcessApi.findCurrentStateById(SEARCH_PROCESS_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> offerService.evaluate(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID,
                UUID.randomUUID()))
                .isInstanceOf(SearchProcessForOfferNotFoundException.class);
        verifyNoInteractions(searchProcessOfferRepository, offerScorer);
    }

    // Also covers another user's process: the lookup is scoped to the authenticated user's id.
    @Test
    void evaluate_processNotFoundForUser_throwsSearchProcessForOfferNotFoundException() {
        givenProcessNotFound();

        assertThatThrownBy(() -> offerService.evaluate(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID,
                UUID.randomUUID()))
                .isInstanceOf(SearchProcessForOfferNotFoundException.class);
        verifyNoInteractions(searchProcessOfferRepository, offerScorer);
    }

    private void givenCurrentConfiguration(boolean active, Long configurationId) {
        when(searchProcessApi.findCurrentStateById(SEARCH_PROCESS_ID))
                .thenReturn(Optional.of(new SearchProcessCurrentState(active, configurationId, null)));
    }

    private void givenCurrentCriteria() {
        when(configurationApi.findCriteriaById(JAVA_CONFIGURATION.id())).thenReturn(Optional.of(CRITERIA));
        when(configurationApi.findReferencesByIds(Set.of(JAVA_CONFIGURATION.id())))
                .thenReturn(Map.of(JAVA_CONFIGURATION.id(), JAVA_CONFIGURATION));
    }

    // Sets createdAt as @CreationTimestamp does when the row is inserted.
    private void givenSaveSetsCreatedAt() {
        when(searchProcessOfferRepository.saveAndFlush(any(SearchProcessOffer.class))).thenAnswer(invocation -> {
            SearchProcessOffer evaluation = invocation.getArgument(0);
            ReflectionTestUtils.setField(evaluation, "createdAt", EVALUATED_AT);
            return evaluation;
        });
    }

    private void givenEvaluationSaveFails(DataIntegrityViolationException violation) {
        givenOwnProcess();
        givenCurrentConfiguration(true, JAVA_CONFIGURATION.id());
        SearchProcessOfferRow evaluated = evaluatedOffer(KOTLIN_CONFIGURATION.id());
        givenEvaluations(evaluated);
        givenCurrentCriteria();
        when(offerScorer.score(evaluated.offer(), SCORING_CRITERIA)).thenReturn(new OfferScore(88, "Encaja con Java."));
        when(searchProcessOfferRepository.saveAndFlush(any(SearchProcessOffer.class))).thenThrow(violation);
    }

    private OfferEvaluationResponse evaluateGivenOffer() {
        return offerService.evaluate(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID, OFFER_PUBLIC_ID);
    }

    private static DataIntegrityViolationException integrityViolation(String sqlState) {
        return new DataIntegrityViolationException("could not execute statement",
                new RuntimeException("constraint violation", new SQLException("violation", sqlState)));
    }

    private SearchProcessOffer captureSavedEvaluation() {
        ArgumentCaptor<SearchProcessOffer> captor = ArgumentCaptor.forClass(SearchProcessOffer.class);
        verify(searchProcessOfferRepository).saveAndFlush(captor.capture());
        return captor.getValue();
    }

    // An offer with one earlier evaluation in the process, under the given configuration.
    private SearchProcessOfferRow evaluatedOffer(Long configurationId) {
        return row(offerWithId(), OFFER_ID, configurationId, new BigDecimal("70.00"), RECEIVED_AT);
    }

    // The evaluator saves the evaluation with the offer's internal id, so the offer needs one.
    private Offer offerWithId() {
        Offer offer = newOffer("Java developer", OFFER_ID);
        ReflectionTestUtils.setField(offer, "id", OFFER_ID);
        ReflectionTestUtils.setField(offer, "publicId", OFFER_PUBLIC_ID);
        return offer;
    }

    private void givenEvaluations(SearchProcessOfferRow... rows) {
        when(searchProcessOfferRepository.findAllBySearchProcessIdAndOfferPublicIdOrderByCreatedAtDesc(
                SEARCH_PROCESS_ID, rows[0].offer().getPublicId()))
                .thenReturn(List.of(rows));
    }

    private Sort sortPassedToRepository() {
        return pageablePassedToRepository().getSort();
    }

    private Pageable pageablePassedToRepository() {
        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(searchProcessOfferRepository).findLatestBySearchProcessId(eq(SEARCH_PROCESS_ID), isNull(),
                captor.capture());
        return captor.getValue();
    }

    // A page of the default request holding exactly these rows.
    private Page<SearchProcessOfferRow> page(SearchProcessOfferRow... rows) {
        return new PageImpl<>(List.of(rows), DEFAULT_PAGEABLE, rows.length);
    }

    private void givenOwnProcess() {
        when(searchProcessApi.findOwnedSearchProcessIdByUser(SEARCH_PROCESS_PUBLIC_ID, USER_ID))
                .thenReturn(Optional.of(SEARCH_PROCESS_ID));
    }

    private void givenProcessNotFound() {
        when(searchProcessApi.findOwnedSearchProcessIdByUser(SEARCH_PROCESS_PUBLIC_ID, USER_ID))
                .thenReturn(Optional.empty());
    }

    private SearchProcessOfferRow row(String title, Long offerId, Long configurationId, BigDecimal score,
                                      Instant receivedAt) {
        return row(newOffer(title, offerId), offerId, configurationId, score, receivedAt);
    }

    private SearchProcessOfferRow row(Offer offer, Long offerId, Long configurationId, BigDecimal score,
                                      Instant receivedAt) {
        SearchProcessOffer searchProcessOffer =
                new SearchProcessOffer(SEARCH_PROCESS_ID, offerId, configurationId, score, justification(score));
        ReflectionTestUtils.setField(searchProcessOffer, "createdAt", receivedAt);
        return new SearchProcessOfferRow(offer, searchProcessOffer, false);
    }

    // Derived from the score, so each evaluation has its own justification.
    private static String justification(BigDecimal score) {
        return "Justification for " + score;
    }

    private SearchProcessOfferRow favourite(SearchProcessOfferRow row) {
        return new SearchProcessOfferRow(row.offer(), row.searchProcessOffer(), true);
    }

    private Offer newOffer(String title, Long offerId) {
        return new Offer(title, "Description", "https://jobs.example.com/" + offerId, TECHNOLOGIES,
                EXPERIENCE, LOCATION, WorkMode.REMOTE, JOB_PLATFORM, ADVERTISER, PUBLICATION_DATE);
    }
}
