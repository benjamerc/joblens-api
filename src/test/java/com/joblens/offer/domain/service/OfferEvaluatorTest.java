package com.joblens.offer.domain.service;

import com.joblens.configuration.api.ConfigurationCriteria;
import com.joblens.configuration.api.ConfigurationWorkMode;
import com.joblens.offer.domain.entity.Offer;
import com.joblens.offer.domain.entity.SearchProcessOffer;
import com.joblens.offer.domain.entity.WorkMode;
import com.joblens.offer.domain.exception.LlmClientException;
import com.joblens.offer.domain.repository.SearchProcessOfferRepository;
import com.joblens.offer.domain.scoring.OfferScore;
import com.joblens.offer.domain.scoring.OfferScorer;
import com.joblens.offer.domain.scoring.ScoringCriteria;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.AdditionalAnswers.returnsFirstArg;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OfferEvaluatorTest {

    private static final long SEARCH_PROCESS_ID = 7L;
    private static final long OFFER_ID = 11L;
    private static final long CONFIGURATION_ID = 3L;
    private static final ScoringCriteria CRITERIA =
            new ScoringCriteria("Java developer", null, null, null, null, null, null);

    @Mock
    private OfferScorer offerScorer;

    @Mock
    private SearchProcessOfferRepository searchProcessOfferRepository;

    private OfferEvaluator offerEvaluator;

    @BeforeEach
    void setUp() {
        offerEvaluator = new OfferEvaluator(offerScorer, searchProcessOfferRepository);
    }

    // toScoringCriteria

    @Test
    void toScoringCriteria_fullCriteria_copiesEveryField() {
        ConfigurationCriteria criteria = new ConfigurationCriteria("Java developer", "Backend roles",
                "Java, Spring Boot", "PHP", "3-5 years", "Madrid", ConfigurationWorkMode.ONSITE);

        assertThat(offerEvaluator.toScoringCriteria(criteria)).isEqualTo(new ScoringCriteria("Java developer",
                "Backend roles", "Java, Spring Boot", "PHP", "3-5 years", "Madrid", WorkMode.ONSITE));
    }

    @ParameterizedTest
    @EnumSource(ConfigurationWorkMode.class)
    void toScoringCriteria_anyWorkMode_mapsToOfferWorkModeOfSameName(ConfigurationWorkMode workMode) {
        assertThat(offerEvaluator.toScoringCriteria(criteriaWithWorkMode(workMode)).workMode().name())
                .isEqualTo(workMode.name());
    }

    @Test
    void toScoringCriteria_nullWorkMode_mapsToNullWorkMode() {
        assertThat(offerEvaluator.toScoringCriteria(criteriaWithWorkMode(null)).workMode()).isNull();
    }

    // evaluate

    @Test
    void evaluate_scoredOffer_savesEvaluationWithScoreAndJustificationAndReturnsIt() {
        Offer offer = offerWithId(OFFER_ID);
        when(offerScorer.score(offer, CRITERIA)).thenReturn(new OfferScore(85, "Encaja con Java."));
        when(searchProcessOfferRepository.saveAndFlush(any(SearchProcessOffer.class))).thenAnswer(returnsFirstArg());

        SearchProcessOffer returned = offerEvaluator.evaluate(SEARCH_PROCESS_ID, offer, CONFIGURATION_ID, CRITERIA);

        ArgumentCaptor<SearchProcessOffer> captor = ArgumentCaptor.forClass(SearchProcessOffer.class);
        verify(searchProcessOfferRepository).saveAndFlush(captor.capture());
        SearchProcessOffer saved = captor.getValue();
        assertThat(saved.getId().getSearchProcessId()).isEqualTo(SEARCH_PROCESS_ID);
        assertThat(saved.getId().getOfferId()).isEqualTo(OFFER_ID);
        assertThat(saved.getId().getConfigurationId()).isEqualTo(CONFIGURATION_ID);
        assertThat(saved.getScore()).isEqualTo(BigDecimal.valueOf(85));
        assertThat(saved.getJustification()).isEqualTo("Encaja con Java.");
        assertThat(saved.isUnread()).isTrue();
        assertThat(returned).isSameAs(saved);
    }

    @Test
    void evaluate_scorerFails_throwsLlmClientExceptionAndSavesNothing() {
        Offer offer = offerWithId(OFFER_ID);
        when(offerScorer.score(offer, CRITERIA)).thenThrow(new LlmClientException("Groq returned HTTP 503"));

        assertThatThrownBy(() -> offerEvaluator.evaluate(SEARCH_PROCESS_ID, offer, CONFIGURATION_ID, CRITERIA))
                .isInstanceOf(LlmClientException.class);
        verify(searchProcessOfferRepository, never()).saveAndFlush(any());
    }

    private static ConfigurationCriteria criteriaWithWorkMode(ConfigurationWorkMode workMode) {
        return new ConfigurationCriteria("Java developer", null, null, null, null, null, workMode);
    }

    private static Offer offerWithId(Long offerId) {
        Offer offer = new Offer("Java developer", "Description", "https://jobs.example.com/" + offerId, null, null,
                null, WorkMode.REMOTE, "Get on Board", "Acme", Instant.parse("2026-01-05T08:00:00Z"));
        ReflectionTestUtils.setField(offer, "id", offerId);
        return offer;
    }
}
