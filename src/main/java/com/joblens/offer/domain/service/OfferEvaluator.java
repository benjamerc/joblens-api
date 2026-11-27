package com.joblens.offer.domain.service;

import com.joblens.configuration.api.ConfigurationCriteria;
import com.joblens.configuration.api.ConfigurationWorkMode;
import com.joblens.offer.domain.entity.Offer;
import com.joblens.offer.domain.entity.SearchProcessOffer;
import com.joblens.offer.domain.entity.WorkMode;
import com.joblens.offer.domain.repository.SearchProcessOfferRepository;
import com.joblens.offer.domain.scoring.OfferScore;
import com.joblens.offer.domain.scoring.OfferScorer;
import com.joblens.offer.domain.scoring.ScoringCriteria;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

/**
 * Scores an offer against a configuration and saves the result as a new evaluation of the offer in a search
 * process. Shared by the ingestion and the manual re-evaluation.
 */
@Service
@RequiredArgsConstructor
public class OfferEvaluator {

    private final OfferScorer offerScorer;
    private final SearchProcessOfferRepository searchProcessOfferRepository;

    public ScoringCriteria toScoringCriteria(ConfigurationCriteria criteria) {
        return new ScoringCriteria(
                criteria.jobPosition(),
                criteria.description(),
                criteria.technologies(),
                criteria.excludedKeywords(),
                criteria.experience(),
                criteria.location(),
                toWorkMode(criteria.workMode()));
    }

    /**
     * Scores the offer and inserts the evaluation, flushing it so a constraint violation surfaces here. Nothing is
     * saved when the scoring fails.
     *
     * @return the saved evaluation
     * @throws com.joblens.offer.domain.exception.LlmClientException if the scoring fails
     * @throws org.springframework.dao.DataIntegrityViolationException if the insert breaks a constraint, for
     *         example when the process already has an evaluation of the offer with that configuration
     */
    public SearchProcessOffer evaluate(Long searchProcessId, Offer offer, Long configurationId,
                                       ScoringCriteria criteria) {
        OfferScore score = offerScorer.score(offer, criteria);
        return searchProcessOfferRepository.saveAndFlush(new SearchProcessOffer(searchProcessId, offer.getId(),
                configurationId, BigDecimal.valueOf(score.score()), score.justification()));
    }

    private WorkMode toWorkMode(ConfigurationWorkMode workMode) {
        return workMode == null ? null : WorkMode.valueOf(workMode.name());
    }
}
