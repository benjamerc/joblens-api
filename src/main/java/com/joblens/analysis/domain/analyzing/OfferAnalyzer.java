package com.joblens.analysis.domain.analyzing;

import com.joblens.analysis.domain.entity.AnalysisResult;
import com.joblens.configuration.api.ConfigurationCriteria;
import com.joblens.infrastructure.llm.LlmClientException;
import com.joblens.offer.api.OfferData;

public interface OfferAnalyzer {

    /**
     * Analyzes the offer for a user, against what they are looking for (the criteria) and their CV.
     *
     * @throws LlmClientException if the call fails or the answer is not valid
     */
    AnalysisResult analyze(OfferData offer, ConfigurationCriteria criteria, String cvText);
}
