package com.joblens.analysis.domain.service;

import com.joblens.analysis.domain.analyzing.OfferAnalyzer;
import com.joblens.analysis.domain.entity.Analysis;
import com.joblens.analysis.domain.entity.AnalysisId;
import com.joblens.analysis.domain.entity.AnalysisResult;
import com.joblens.analysis.domain.exception.AnalysisAlreadyExistsException;
import com.joblens.analysis.domain.exception.AnalysisLimitExceededException;
import com.joblens.analysis.domain.exception.AnalysisUnavailableException;
import com.joblens.analysis.domain.exception.OfferForAnalysisNotFoundException;
import com.joblens.analysis.domain.exception.SearchProcessForAnalysisNotFoundException;
import com.joblens.analysis.domain.exception.SearchProcessWithoutConfigurationForAnalysisException;
import com.joblens.analysis.domain.exception.SearchProcessWithoutCvException;
import com.joblens.analysis.domain.repository.AnalysisRepository;
import com.joblens.analysis.web.dto.response.AnalysisResponse;
import com.joblens.authentication.api.AuthenticatedUser;
import com.joblens.configuration.api.ConfigurationApi;
import com.joblens.configuration.api.ConfigurationCriteria;
import com.joblens.configuration.api.ConfigurationReference;
import com.joblens.cv.api.CvApi;
import com.joblens.cv.api.CvReference;
import com.joblens.infrastructure.llm.LlmClientException;
import com.joblens.offer.api.OfferApi;
import com.joblens.offer.api.OfferData;
import com.joblens.searchprocess.api.SearchProcessApi;
import com.joblens.searchprocess.api.SearchProcessCurrentState;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class AnalysisService {

    private static final String UNIQUE_VIOLATION_SQL_STATE = "23505";

    private final AnalysisRepository analysisRepository;
    private final SearchProcessApi searchProcessApi;
    private final OfferApi offerApi;
    private final ConfigurationApi configurationApi;
    private final CvApi cvApi;
    private final OfferAnalyzer offerAnalyzer;
    private final AnalysisRateLimiter analysisRateLimiter;
    private final AnalysisMapper analysisMapper;

    /**
     * Returns the analyses of the offer in the search process, newest first.
     *
     * @throws SearchProcessForAnalysisNotFoundException if the process is not found or not owned by the user
     * @throws OfferForAnalysisNotFoundException         if the process has no evaluation of that offer
     */
    public List<AnalysisResponse> list(AuthenticatedUser authenticatedUser, UUID searchProcessPublicId,
                                       UUID offerPublicId) {
        Long searchProcessId = findOwnedSearchProcessId(authenticatedUser, searchProcessPublicId);
        OfferData offer = findEvaluatedOffer(searchProcessId, offerPublicId);
        List<Analysis> analyses = analysisRepository
                .findAllBySearchProcessIdAndOfferIdOrderByCreatedAtDesc(searchProcessId, offer.id());
        Map<Long, ConfigurationReference> configurations = configurationApi.findReferencesByIds(analyses.stream()
                .map(analysis -> analysis.getId().getConfigurationId())
                .collect(Collectors.toSet()));
        Map<Long, CvReference> cvs = cvApi.findReferencesByIds(analyses.stream()
                .map(analysis -> analysis.getId().getCvId())
                .collect(Collectors.toSet()));
        return analyses.stream()
                .map(analysis -> analysisMapper.toResponse(analysis,
                        configurations.get(analysis.getId().getConfigurationId()),
                        cvs.get(analysis.getId().getCvId())))
                .toList();
    }

    /**
     * Analyzes the offer with the process's current configuration and CV and saves the result. Allowed whether the
     * process is active or paused. Not transactional on purpose: it waits for Groq, which is slow, so no database
     * transaction stays open during the call.
     *
     * @throws SearchProcessForAnalysisNotFoundException             if the process is not found or not owned by
     *                                                               the user
     * @throws OfferForAnalysisNotFoundException                     if the process has no evaluation of that offer
     * @throws SearchProcessWithoutConfigurationForAnalysisException if the process has no current configuration
     * @throws SearchProcessWithoutCvException                       if the process has no CV
     * @throws AnalysisAlreadyExistsException                        if the offer is already analyzed with the
     *                                                               current configuration and CV
     * @throws AnalysisLimitExceededException                        if the user reached the daily limit of analyses
     * @throws AnalysisUnavailableException                          if the LLM call fails; nothing is saved
     */
    public AnalysisResponse generate(AuthenticatedUser authenticatedUser, UUID searchProcessPublicId,
                                     UUID offerPublicId) {
        Long searchProcessId = findOwnedSearchProcessId(authenticatedUser, searchProcessPublicId);
        OfferData offer = findEvaluatedOffer(searchProcessId, offerPublicId);
        // Empty when the process was deleted after the ownership check.
        SearchProcessCurrentState state = searchProcessApi.findCurrentStateById(searchProcessId)
                .orElseThrow(SearchProcessForAnalysisNotFoundException::new);
        Long configurationId = state.currentConfigurationId();
        if (configurationId == null) {
            throw new SearchProcessWithoutConfigurationForAnalysisException();
        }
        Long cvId = state.cvId();
        if (cvId == null) {
            throw new SearchProcessWithoutCvException();
        }
        if (analysisRepository.existsById(new AnalysisId(searchProcessId, offer.id(), configurationId, cvId))) {
            throw new AnalysisAlreadyExistsException();
        }
        ConfigurationCriteria criteria = configurationApi.findCriteriaById(configurationId)
                .orElseThrow(() -> new IllegalStateException("Configuration " + configurationId + " not found"));
        // Scoped by user: the process's CV must belong to the process's owner.
        String cvText = cvApi.findOwnedCvContentByUser(cvId, authenticatedUser.id())
                .orElseThrow(() -> new IllegalStateException(
                        "CV " + cvId + " not found for user " + authenticatedUser.id()));
        ConfigurationReference configuration = configurationApi.findReferencesByIds(Set.of(configurationId))
                .get(configurationId);
        CvReference cv = cvApi.findReferencesByIds(Set.of(cvId)).get(cvId);
        // Counts even if the LLM call then fails, since the quota may already be spent.
        analysisRateLimiter.acquire(authenticatedUser.id());
        AnalysisResult result;
        try {
            result = offerAnalyzer.analyze(offer, criteria, cvText);
        } catch (LlmClientException e) {
            log.warn("Offer {} not analyzed for search process {}: LLM call failed", offerPublicId, searchProcessId,
                    e);
            throw new AnalysisUnavailableException();
        }
        Analysis analysis;
        try {
            analysis = analysisRepository.saveAndFlush(
                    new Analysis(searchProcessId, offer.id(), configurationId, cvId, result));
        } catch (DataIntegrityViolationException e) {
            // Another request saved the same analysis during the LLM call; any other violation is unexpected.
            if (isUniqueViolation(e)) {
                throw new AnalysisAlreadyExistsException();
            }
            throw e;
        }
        return analysisMapper.toResponse(analysis, configuration, cv);
    }

    private Long findOwnedSearchProcessId(AuthenticatedUser authenticatedUser, UUID searchProcessPublicId) {
        return searchProcessApi.findOwnedSearchProcessIdByUser(searchProcessPublicId, authenticatedUser.id())
                .orElseThrow(SearchProcessForAnalysisNotFoundException::new);
    }

    private OfferData findEvaluatedOffer(Long searchProcessId, UUID offerPublicId) {
        return offerApi.findEvaluatedOffer(searchProcessId, offerPublicId)
                .orElseThrow(OfferForAnalysisNotFoundException::new);
    }

    private static boolean isUniqueViolation(DataIntegrityViolationException e) {
        for (Throwable cause = e; cause != null; cause = cause.getCause()) {
            if (cause instanceof SQLException sqlException
                    && UNIQUE_VIOLATION_SQL_STATE.equals(sqlException.getSQLState())) {
                return true;
            }
        }
        return false;
    }
}
