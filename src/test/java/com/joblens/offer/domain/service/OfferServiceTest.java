package com.joblens.offer.domain.service;

import com.joblens.authentication.api.AuthenticatedUser;
import com.joblens.configuration.api.ConfigurationApi;
import com.joblens.configuration.api.ConfigurationReference;
import com.joblens.offer.domain.entity.Offer;
import com.joblens.offer.domain.entity.SearchProcessOffer;
import com.joblens.offer.domain.entity.WorkMode;
import com.joblens.offer.domain.exception.OfferNotFoundException;
import com.joblens.offer.domain.exception.SearchProcessForOfferNotFoundException;
import com.joblens.offer.domain.repository.SearchProcessOfferRepository;
import com.joblens.offer.domain.repository.SearchProcessOfferRow;
import com.joblens.offer.web.dto.response.OfferDetailResponse;
import com.joblens.offer.web.dto.response.OfferEvaluationResponse;
import com.joblens.offer.web.dto.response.OfferSummaryResponse;
import com.joblens.searchprocess.api.SearchProcessApi;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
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

    @Mock
    private SearchProcessOfferRepository searchProcessOfferRepository;

    @Mock
    private SearchProcessApi searchProcessApi;

    @Mock
    private ConfigurationApi configurationApi;

    @Captor
    private ArgumentCaptor<Collection<Long>> configurationIdsCaptor;

    private OfferService offerService;

    @BeforeEach
    void setUp() {
        offerService = new OfferService(searchProcessOfferRepository, searchProcessApi, configurationApi,
                new OfferMapperImpl());
    }

    // list

    @Test
    void list_severalOffers_returnsResponsesInRepositoryOrder() {
        givenOwnProcess();
        SearchProcessOfferRow newest = row("Java developer", 11L, 3L, new BigDecimal("90.00"), RECEIVED_AT);
        SearchProcessOfferRow oldest = row("Kotlin developer", 12L, 3L, new BigDecimal("60.00"),
                Instant.parse("2026-01-10T08:00:00Z"));
        when(searchProcessOfferRepository.findLatestBySearchProcessIdOrderByCreatedAtDesc(SEARCH_PROCESS_ID))
                .thenReturn(List.of(newest, oldest));
        when(configurationApi.findReferencesByIds(any())).thenReturn(Map.of(3L, JAVA_CONFIGURATION));

        List<OfferSummaryResponse> responses = offerService.list(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID);

        assertThat(responses).containsExactly(
                new OfferSummaryResponse(newest.offer().getPublicId(), "Java developer", TECHNOLOGIES, EXPERIENCE,
                        LOCATION, WorkMode.REMOTE, JOB_PLATFORM, ADVERTISER, PUBLICATION_DATE, RECEIVED_AT,
                        new BigDecimal("90.00"), true, JAVA_CONFIGURATION.publicId(), "Java Madrid"),
                new OfferSummaryResponse(oldest.offer().getPublicId(), "Kotlin developer", TECHNOLOGIES, EXPERIENCE,
                        LOCATION, WorkMode.REMOTE, JOB_PLATFORM, ADVERTISER, PUBLICATION_DATE,
                        Instant.parse("2026-01-10T08:00:00Z"), new BigDecimal("60.00"), true,
                        JAVA_CONFIGURATION.publicId(), "Java Madrid"));
    }

    @Test
    void list_offersFromSeveralConfigurations_looksUpDistinctIdsOnceAndMapsEachRowToItsConfiguration() {
        givenOwnProcess();
        SearchProcessOfferRow java = row("Java developer", 11L, 3L, new BigDecimal("90.00"), RECEIVED_AT);
        SearchProcessOfferRow kotlin = row("Kotlin developer", 12L, 4L, new BigDecimal("70.00"), RECEIVED_AT);
        SearchProcessOfferRow spring = row("Spring developer", 13L, 3L, new BigDecimal("60.00"), RECEIVED_AT);
        when(searchProcessOfferRepository.findLatestBySearchProcessIdOrderByCreatedAtDesc(SEARCH_PROCESS_ID))
                .thenReturn(List.of(java, kotlin, spring));
        when(configurationApi.findReferencesByIds(any()))
                .thenReturn(Map.of(3L, JAVA_CONFIGURATION, 4L, KOTLIN_CONFIGURATION));

        List<OfferSummaryResponse> responses = offerService.list(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID);

        // A single verify with a captor fails if the api is called more than once (for example, once per row).
        verify(configurationApi).findReferencesByIds(configurationIdsCaptor.capture());
        assertThat(configurationIdsCaptor.getValue()).containsExactlyInAnyOrder(3L, 4L);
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
        when(searchProcessOfferRepository.findLatestBySearchProcessIdOrderByCreatedAtDesc(SEARCH_PROCESS_ID))
                .thenReturn(List.of(row));
        when(configurationApi.findReferencesByIds(any())).thenReturn(Map.of());

        assertThat(offerService.list(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID))
                .singleElement()
                .extracting(OfferSummaryResponse::configurationPublicId, OfferSummaryResponse::configurationName)
                .containsOnlyNulls();
    }

    @Test
    void list_noOffers_returnsEmptyList() {
        givenOwnProcess();
        when(searchProcessOfferRepository.findLatestBySearchProcessIdOrderByCreatedAtDesc(SEARCH_PROCESS_ID))
                .thenReturn(List.of());

        assertThat(offerService.list(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID)).isEmpty();
    }

    // Also covers another user's process: the lookup is scoped to the authenticated user's id.
    @Test
    void list_processNotFoundForUser_throwsSearchProcessForOfferNotFoundException() {
        givenProcessNotFound();

        assertThatThrownBy(() -> offerService.list(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID))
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
                JOB_PLATFORM, ADVERTISER, PUBLICATION_DATE, RECEIVED_AT, new BigDecimal("90.00"), false,
                KOTLIN_CONFIGURATION.publicId(), "Kotlin Madrid", List.of(
                        new OfferEvaluationResponse(KOTLIN_CONFIGURATION.publicId(), "Kotlin Madrid",
                                new BigDecimal("90.00"), RECEIVED_AT),
                        new OfferEvaluationResponse(JAVA_CONFIGURATION.publicId(), "Java Madrid",
                                new BigDecimal("60.00"), Instant.parse("2026-01-10T08:00:00Z")))));
    }

    @Test
    void get_unreadEvaluations_marksOnlyCurrentEvaluationAsRead() {
        givenOwnProcess();
        Offer offer = newOffer("Java developer", OFFER_ID);
        SearchProcessOfferRow current = row(offer, OFFER_ID, 4L, new BigDecimal("90.00"), RECEIVED_AT);
        SearchProcessOfferRow older = row(offer, OFFER_ID, 3L, new BigDecimal("60.00"),
                Instant.parse("2026-01-10T08:00:00Z"));
        givenEvaluations(current, older);

        OfferDetailResponse response = offerService.get(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID,
                offer.getPublicId());

        assertThat(current.searchProcessOffer().isUnread()).isFalse();
        assertThat(older.searchProcessOffer().isUnread()).isTrue();
        assertThat(response.unread()).isFalse();
    }

    @Test
    void get_currentEvaluationAlreadyRead_staysRead() {
        givenOwnProcess();
        Offer offer = newOffer("Java developer", OFFER_ID);
        SearchProcessOfferRow current = row(offer, OFFER_ID, 4L, new BigDecimal("90.00"), RECEIVED_AT);
        ReflectionTestUtils.setField(current.searchProcessOffer(), "unread", false);
        givenEvaluations(current);

        OfferDetailResponse response = offerService.get(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID,
                offer.getPublicId());

        assertThat(current.searchProcessOffer().isUnread()).isFalse();
        assertThat(response.unread()).isFalse();
    }

    @Test
    void get_evaluationsFromSeveralConfigurations_looksUpDistinctIdsOnce() {
        givenOwnProcess();
        Offer offer = newOffer("Java developer", OFFER_ID);
        givenEvaluations(
                row(offer, OFFER_ID, 4L, new BigDecimal("90.00"), RECEIVED_AT),
                row(offer, OFFER_ID, 3L, new BigDecimal("70.00"), Instant.parse("2026-01-12T08:00:00Z")),
                row(offer, OFFER_ID, 5L, new BigDecimal("60.00"), Instant.parse("2026-01-10T08:00:00Z")));

        offerService.get(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID, offer.getPublicId());

        // A single verify with a captor fails if the api is called more than once (for example, once per row).
        verify(configurationApi).findReferencesByIds(configurationIdsCaptor.capture());
        assertThat(configurationIdsCaptor.getValue()).containsExactlyInAnyOrder(3L, 4L, 5L);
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

    private void givenEvaluations(SearchProcessOfferRow... rows) {
        when(searchProcessOfferRepository.findAllBySearchProcessIdAndOfferPublicIdOrderByCreatedAtDesc(
                SEARCH_PROCESS_ID, rows[0].offer().getPublicId()))
                .thenReturn(List.of(rows));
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
                new SearchProcessOffer(SEARCH_PROCESS_ID, offerId, configurationId, score);
        ReflectionTestUtils.setField(searchProcessOffer, "createdAt", receivedAt);
        return new SearchProcessOfferRow(offer, searchProcessOffer);
    }

    private Offer newOffer(String title, Long offerId) {
        return new Offer(title, "Description", "https://jobs.example.com/" + offerId, TECHNOLOGIES,
                EXPERIENCE, LOCATION, WorkMode.REMOTE, JOB_PLATFORM, ADVERTISER, PUBLICATION_DATE);
    }
}
