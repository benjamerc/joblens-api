package com.joblens.offer.domain.service;

import com.joblens.authentication.api.AuthenticatedUser;
import com.joblens.configuration.api.ConfigurationApi;
import com.joblens.configuration.api.ConfigurationCriteria;
import com.joblens.configuration.api.ConfigurationReference;
import com.joblens.infrastructure.web.PageResponse;
import com.joblens.offer.domain.entity.SearchProcessOffer;
import com.joblens.offer.domain.exception.EvaluationAlreadyExistsException;
import com.joblens.offer.domain.exception.EvaluationLimitExceededException;
import com.joblens.offer.domain.exception.EvaluationUnavailableException;
import com.joblens.offer.domain.exception.LlmClientException;
import com.joblens.offer.domain.exception.OfferNotFoundException;
import com.joblens.offer.domain.exception.SearchProcessForOfferNotFoundException;
import com.joblens.offer.domain.exception.SearchProcessWithoutConfigurationException;
import com.joblens.offer.domain.repository.SearchProcessOfferRepository;
import com.joblens.offer.domain.repository.SearchProcessOfferRow;
import com.joblens.offer.web.dto.response.OfferDetailResponse;
import com.joblens.offer.web.dto.response.OfferEvaluationResponse;
import com.joblens.offer.web.dto.response.OfferSummaryResponse;
import com.joblens.searchprocess.api.SearchProcessApi;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class OfferService {

    private static final String UNIQUE_VIOLATION_SQL_STATE = "23505";

    private final SearchProcessOfferRepository searchProcessOfferRepository;
    private final SearchProcessApi searchProcessApi;
    private final ConfigurationApi configurationApi;
    private final OfferMapper offerMapper;
    private final OfferEvaluator offerEvaluator;
    private final EvaluationRateLimiter evaluationRateLimiter;

    /**
     * Returns a page of the offers of a search process, ordered by {@code sort} over their latest
     * evaluation (see {@link com.joblens.offer.domain.entity.SearchProcessOffer}). Each offer appears
     * once, along with that evaluation, its configuration and whether it is favourite.
     *
     * @param favourite {@code null} returns every offer, {@code true} only favourite ones and
     *                  {@code false} only non-favourite ones
     * @param sort      the order of the offers, tie-breakers included (see {@link OfferSort})
     * @param page      the 0-based page number
     * @param size      the page size
     * @throws SearchProcessForOfferNotFoundException if the process is not found or not owned by the user
     */
    public PageResponse<OfferSummaryResponse> list(AuthenticatedUser authenticatedUser, UUID searchProcessPublicId,
                                                   Boolean favourite, OfferSort sort, int page, int size) {
        Long searchProcessId = searchProcessApi
                .findOwnedSearchProcessIdByUser(searchProcessPublicId, authenticatedUser.id())
                .orElseThrow(SearchProcessForOfferNotFoundException::new);
        Page<SearchProcessOfferRow> rows = searchProcessOfferRepository
                .findLatestBySearchProcessId(searchProcessId, favourite, PageRequest.of(page, size, sort.toSort()));
        Set<Long> configurationIds = rows.stream()
                .map(row -> row.searchProcessOffer().getId().getConfigurationId())
                .collect(Collectors.toSet());
        Map<Long, ConfigurationReference> configurations = configurationApi.findReferencesByIds(configurationIds);
        return PageResponse.from(rows
                .map(row -> offerMapper.toSummary(row.offer(), row.searchProcessOffer(),
                        configurations.get(row.searchProcessOffer().getId().getConfigurationId()),
                        row.favourite())));
    }

    /**
     * Returns the offer with its current evaluation (the newest one), the history of its evaluations
     * in the search process (newest first, current one included) and whether it is favourite.
     * Marks the current evaluation as read.
     *
     * @throws SearchProcessForOfferNotFoundException if the process is not found or not owned by the user
     * @throws OfferNotFoundException                 if the process has no evaluation of that offer
     */
    @Transactional
    public OfferDetailResponse get(AuthenticatedUser authenticatedUser, UUID searchProcessPublicId,
                                   UUID offerPublicId) {
        Long searchProcessId = searchProcessApi
                .findOwnedSearchProcessIdByUser(searchProcessPublicId, authenticatedUser.id())
                .orElseThrow(SearchProcessForOfferNotFoundException::new);
        List<SearchProcessOfferRow> rows = searchProcessOfferRepository
                .findAllBySearchProcessIdAndOfferPublicIdOrderByCreatedAtDesc(searchProcessId, offerPublicId);
        if (rows.isEmpty()) {
            throw new OfferNotFoundException();
        }
        SearchProcessOfferRow current = rows.getFirst();
        current.searchProcessOffer().markAsRead();
        Set<Long> configurationIds = rows.stream()
                .map(row -> row.searchProcessOffer().getId().getConfigurationId())
                .collect(Collectors.toSet());
        Map<Long, ConfigurationReference> configurations = configurationApi.findReferencesByIds(configurationIds);
        List<OfferEvaluationResponse> evaluations = rows.stream()
                .map(row -> offerMapper.toEvaluation(row.searchProcessOffer(),
                        configurations.get(row.searchProcessOffer().getId().getConfigurationId())))
                .toList();
        return offerMapper.toDetail(current.offer(), current.searchProcessOffer(),
                configurations.get(current.searchProcessOffer().getId().getConfigurationId()), current.favourite(),
                evaluations);
    }

    /**
     * Scores the offer again with the process's current configuration and saves the result as a new, unread
     * evaluation, which becomes the current one. Allowed whether the process is active or paused. Not transactional
     * on purpose: it waits for Groq, which is slow, so no database transaction stays open during the call.
     *
     * @throws SearchProcessForOfferNotFoundException      if the process is not found or not owned by the user
     * @throws SearchProcessWithoutConfigurationException  if the process has no current configuration
     * @throws OfferNotFoundException                      if the process has no evaluation of that offer
     * @throws EvaluationAlreadyExistsException            if the offer is already evaluated with the current
     *                                                     configuration
     * @throws EvaluationLimitExceededException            if the user reached the daily limit of evaluations
     * @throws EvaluationUnavailableException             if the LLM call fails; nothing is saved
     */
    public OfferEvaluationResponse evaluate(AuthenticatedUser authenticatedUser, UUID searchProcessPublicId,
                                            UUID offerPublicId) {
        Long searchProcessId = searchProcessApi
                .findOwnedSearchProcessIdByUser(searchProcessPublicId, authenticatedUser.id())
                .orElseThrow(SearchProcessForOfferNotFoundException::new);
        // Empty when the process was deleted after the ownership check.
        Long configurationId = searchProcessApi.findCurrentStateById(searchProcessId)
                .orElseThrow(SearchProcessForOfferNotFoundException::new)
                .currentConfigurationId();
        if (configurationId == null) {
            throw new SearchProcessWithoutConfigurationException();
        }
        List<SearchProcessOfferRow> rows = searchProcessOfferRepository
                .findAllBySearchProcessIdAndOfferPublicIdOrderByCreatedAtDesc(searchProcessId, offerPublicId);
        if (rows.isEmpty()) {
            throw new OfferNotFoundException();
        }
        if (rows.stream().anyMatch(
                row -> configurationId.equals(row.searchProcessOffer().getId().getConfigurationId()))) {
            throw new EvaluationAlreadyExistsException();
        }
        ConfigurationCriteria criteria = configurationApi.findCriteriaById(configurationId)
                .orElseThrow(() -> new IllegalStateException("Configuration " + configurationId + " not found"));
        ConfigurationReference configuration = configurationApi.findReferencesByIds(Set.of(configurationId))
                .get(configurationId);
        // Counts even if the LLM call then fails, since the quota may already be spent.
        evaluationRateLimiter.acquire(authenticatedUser.id());
        SearchProcessOffer evaluation;
        try {
            evaluation = offerEvaluator.evaluate(searchProcessId, rows.getFirst().offer(), configurationId,
                    offerEvaluator.toScoringCriteria(criteria));
        } catch (LlmClientException e) {
            log.warn("Offer {} not evaluated for search process {}: LLM call failed", offerPublicId, searchProcessId,
                    e);
            throw new EvaluationUnavailableException();
        } catch (DataIntegrityViolationException e) {
            // Another request saved the same evaluation during the LLM call; any other violation is unexpected.
            if (isUniqueViolation(e)) {
                throw new EvaluationAlreadyExistsException();
            }
            throw e;
        }
        return offerMapper.toEvaluation(evaluation, configuration);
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
