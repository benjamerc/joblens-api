package com.joblens.offer.domain.service;

import com.joblens.authentication.api.AuthenticatedUser;
import com.joblens.offer.domain.entity.Offer;
import com.joblens.offer.domain.entity.SearchProcessOffer;
import com.joblens.offer.domain.entity.WorkMode;
import com.joblens.offer.domain.exception.SearchProcessForOfferNotFoundException;
import com.joblens.offer.domain.repository.SearchProcessOfferRepository;
import com.joblens.offer.domain.repository.SearchProcessOfferRow;
import com.joblens.offer.web.dto.response.OfferSummaryResponse;
import com.joblens.searchprocess.api.SearchProcessApi;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OfferServiceTest {

    private static final long USER_ID = 42L;
    private static final long SEARCH_PROCESS_ID = 7L;
    private static final AuthenticatedUser AUTHENTICATED_USER = new AuthenticatedUser(USER_ID, UUID.randomUUID());
    private static final UUID SEARCH_PROCESS_PUBLIC_ID = UUID.randomUUID();
    private static final String TECHNOLOGIES = "Java, Spring Boot, PostgreSQL";
    private static final String EXPERIENCE = "3-5 years";
    private static final String LOCATION = "Madrid";
    private static final String JOB_PLATFORM = "LinkedIn";
    private static final String ADVERTISER = "Acme";
    private static final Instant PUBLICATION_DATE = Instant.parse("2026-01-05T08:00:00Z");
    private static final Instant RECEIVED_AT = Instant.parse("2026-01-15T10:00:00Z");

    @Mock
    private SearchProcessOfferRepository searchProcessOfferRepository;

    @Mock
    private SearchProcessApi searchProcessApi;

    private OfferService offerService;

    @BeforeEach
    void setUp() {
        offerService = new OfferService(searchProcessOfferRepository, searchProcessApi, new OfferMapperImpl());
    }

    // list

    @Test
    void list_severalOffers_returnsResponsesInRepositoryOrder() {
        givenOwnProcess();
        SearchProcessOfferRow newest = row("Java developer", 11L, new BigDecimal("90.00"), RECEIVED_AT);
        SearchProcessOfferRow oldest = row("Kotlin developer", 12L, new BigDecimal("60.00"),
                Instant.parse("2026-01-10T08:00:00Z"));
        when(searchProcessOfferRepository.findLatestBySearchProcessIdOrderByCreatedAtDesc(SEARCH_PROCESS_ID))
                .thenReturn(List.of(newest, oldest));

        List<OfferSummaryResponse> responses = offerService.list(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID);

        assertThat(responses).containsExactly(
                new OfferSummaryResponse(newest.offer().getPublicId(), "Java developer", TECHNOLOGIES, EXPERIENCE,
                        LOCATION, WorkMode.REMOTE, JOB_PLATFORM, ADVERTISER, PUBLICATION_DATE, RECEIVED_AT,
                        new BigDecimal("90.00"), true),
                new OfferSummaryResponse(oldest.offer().getPublicId(), "Kotlin developer", TECHNOLOGIES, EXPERIENCE,
                        LOCATION, WorkMode.REMOTE, JOB_PLATFORM, ADVERTISER, PUBLICATION_DATE,
                        Instant.parse("2026-01-10T08:00:00Z"), new BigDecimal("60.00"), true));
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

    private void givenOwnProcess() {
        when(searchProcessApi.findOwnedSearchProcessIdByUser(SEARCH_PROCESS_PUBLIC_ID, USER_ID))
                .thenReturn(Optional.of(SEARCH_PROCESS_ID));
    }

    private void givenProcessNotFound() {
        when(searchProcessApi.findOwnedSearchProcessIdByUser(SEARCH_PROCESS_PUBLIC_ID, USER_ID))
                .thenReturn(Optional.empty());
    }

    private SearchProcessOfferRow row(String title, Long offerId, BigDecimal score, Instant receivedAt) {
        Offer offer = new Offer(title, "Description", "https://jobs.example.com/" + offerId, TECHNOLOGIES,
                EXPERIENCE, LOCATION, WorkMode.REMOTE, JOB_PLATFORM, ADVERTISER, PUBLICATION_DATE);
        SearchProcessOffer searchProcessOffer = new SearchProcessOffer(SEARCH_PROCESS_ID, offerId, 3L, score);
        ReflectionTestUtils.setField(searchProcessOffer, "createdAt", receivedAt);
        return new SearchProcessOfferRow(offer, searchProcessOffer);
    }
}
