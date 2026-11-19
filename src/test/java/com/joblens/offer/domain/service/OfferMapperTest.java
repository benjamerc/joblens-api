package com.joblens.offer.domain.service;

import com.joblens.configuration.api.ConfigurationReference;
import com.joblens.offer.domain.entity.Offer;
import com.joblens.offer.domain.entity.SearchProcessOffer;
import com.joblens.offer.domain.entity.WorkMode;
import com.joblens.offer.web.dto.response.OfferDetailResponse;
import com.joblens.offer.web.dto.response.OfferEvaluationResponse;
import com.joblens.offer.web.dto.response.OfferSummaryResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class OfferMapperTest {

    private static final String TITLE = "Backend Java developer";
    private static final String DESCRIPTION = "Build REST APIs with Spring Boot";
    private static final String URL = "https://jobs.example.com/offers/123";
    private static final String TECHNOLOGIES = "Java, Spring Boot, PostgreSQL";
    private static final String EXPERIENCE = "3-5 years";
    private static final String LOCATION = "Madrid";
    private static final String JOB_PLATFORM = "LinkedIn";
    private static final String ADVERTISER = "Acme";
    private static final Instant PUBLICATION_DATE = Instant.parse("2026-01-10T08:00:00Z");
    private static final Instant OFFER_CREATED_AT = Instant.parse("2026-01-12T09:00:00Z");
    private static final Instant RECEIVED_AT = Instant.parse("2026-01-15T10:00:00Z");
    private static final BigDecimal SCORE = new BigDecimal("87.50");
    private static final String JUSTIFICATION = "Encaja con Java y Spring Boot en Madrid";
    private static final UUID CONFIGURATION_PUBLIC_ID = UUID.fromString("5d6e7f8a-9b0c-4d1e-8f2a-3b4c5d6e7f8a");
    private static final String CONFIGURATION_NAME = "Java Madrid";

    private final OfferMapper offerMapper = new OfferMapperImpl();

    private Offer offer;
    private SearchProcessOffer searchProcessOffer;
    private ConfigurationReference configuration;

    @BeforeEach
    void setUp() {
        offer = new Offer(TITLE, DESCRIPTION, URL, TECHNOLOGIES, EXPERIENCE, LOCATION, WorkMode.HYBRID,
                JOB_PLATFORM, ADVERTISER, PUBLICATION_DATE);
        ReflectionTestUtils.setField(offer, "createdAt", OFFER_CREATED_AT);

        searchProcessOffer = new SearchProcessOffer(7L, 11L, 13L, SCORE, JUSTIFICATION);
        ReflectionTestUtils.setField(searchProcessOffer, "createdAt", RECEIVED_AT);
        ReflectionTestUtils.setField(searchProcessOffer, "unread", false);

        configuration = new ConfigurationReference(13L, CONFIGURATION_PUBLIC_ID, CONFIGURATION_NAME);
    }

    @Test
    void toSummary_offerSearchProcessOfferAndConfiguration_mapsAllFields() {
        OfferSummaryResponse response = offerMapper.toSummary(offer, searchProcessOffer, configuration, true);

        assertThat(response).isEqualTo(new OfferSummaryResponse(
                offer.getPublicId(),
                TITLE,
                TECHNOLOGIES,
                EXPERIENCE,
                LOCATION,
                WorkMode.HYBRID,
                JOB_PLATFORM,
                ADVERTISER,
                PUBLICATION_DATE,
                RECEIVED_AT,
                SCORE,
                JUSTIFICATION,
                false,
                CONFIGURATION_PUBLIC_ID,
                CONFIGURATION_NAME,
                true
        ));
    }

    @Test
    void toSummary_nullConfiguration_leavesConfigurationFieldsNull() {
        OfferSummaryResponse response = offerMapper.toSummary(offer, searchProcessOffer, null, false);

        assertThat(response.publicId()).isEqualTo(offer.getPublicId());
        assertThat(response.configurationPublicId()).isNull();
        assertThat(response.configurationName()).isNull();
    }

    @Test
    void toDetail_offerSearchProcessOfferConfigurationAndEvaluations_mapsAllFields() {
        List<OfferEvaluationResponse> evaluations = List.of(
                new OfferEvaluationResponse(CONFIGURATION_PUBLIC_ID, CONFIGURATION_NAME, SCORE, JUSTIFICATION,
                        RECEIVED_AT));

        OfferDetailResponse response =
                offerMapper.toDetail(offer, searchProcessOffer, configuration, true, evaluations);

        assertThat(response).isEqualTo(new OfferDetailResponse(
                offer.getPublicId(),
                TITLE,
                DESCRIPTION,
                URL,
                TECHNOLOGIES,
                EXPERIENCE,
                LOCATION,
                WorkMode.HYBRID,
                JOB_PLATFORM,
                ADVERTISER,
                PUBLICATION_DATE,
                RECEIVED_AT,
                SCORE,
                JUSTIFICATION,
                CONFIGURATION_PUBLIC_ID,
                CONFIGURATION_NAME,
                true,
                evaluations
        ));
    }

    @Test
    void toDetail_nullConfiguration_leavesConfigurationFieldsNull() {
        OfferDetailResponse response = offerMapper.toDetail(offer, searchProcessOffer, null, false, List.of());

        assertThat(response.publicId()).isEqualTo(offer.getPublicId());
        assertThat(response.configurationPublicId()).isNull();
        assertThat(response.configurationName()).isNull();
    }
}
