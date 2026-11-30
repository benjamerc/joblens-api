package com.joblens.offer.infrastructure.getonboard;

import com.joblens.configuration.api.ConfigurationApi;
import com.joblens.configuration.api.ConfigurationCriteria;
import com.joblens.configuration.api.ConfigurationWorkMode;
import com.joblens.offer.domain.entity.Offer;
import com.joblens.offer.domain.entity.WorkMode;
import com.joblens.offer.domain.exception.LlmClientException;
import com.joblens.offer.domain.normalization.OfferNormalizer;
import com.joblens.offer.domain.repository.OfferRepository;
import com.joblens.offer.domain.repository.SearchProcessOfferRepository;
import com.joblens.offer.domain.scoring.ScoringCriteria;
import com.joblens.offer.domain.service.OfferEvaluator;
import com.joblens.offer.infrastructure.getonboard.dto.GetOnBoardJob;
import com.joblens.searchprocess.api.SearchProcessApi;
import com.joblens.searchprocess.api.SearchProcessCurrentState;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;

/**
 * Ingestion of offers from Get on Board for one search process: fetches the offers, normalizes the
 * new ones, scores each one against the process's current configuration and saves the results. Not
 * transactional on purpose: the LLM calls are slow, so each save commits on its own.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class GetOnBoardIngestionService {

    private static final IngestionSummary NOTHING_INGESTED = new IngestionSummary(0, 0, 0, 0);

    private final SearchProcessApi searchProcessApi;
    private final ConfigurationApi configurationApi;
    private final GetOnBoardClient getOnBoardClient;
    private final GetOnBoardSearchMapper searchMapper;
    private final GetOnBoardJobMapper jobMapper;
    private final OfferNormalizer offerNormalizer;
    private final OfferEvaluator offerEvaluator;
    private final OfferRepository offerRepository;
    private final SearchProcessOfferRepository searchProcessOfferRepository;
    private final IngestionProperties properties;
    private final ImmediateIngestionRateLimiter immediateIngestionRateLimiter;
    // The first-configuration listener and the periodic cycle may ask for the same process at the same time.
    private final Set<Long> runningProcessIds = ConcurrentHashMap.newKeySet();

    /**
     * Fetches the offers matching the process's current configuration, drops those whose work mode differs from
     * the configuration's (when it has one), normalizes the new ones and scores every remaining offer the process
     * has not evaluated yet, under any configuration. A failure while processing one offer only skips that offer.
     *
     * @return all zeros when the process does not exist, is paused, has no configuration or is already being
     *         ingested
     * @throws com.joblens.offer.domain.exception.GetOnBoardClientException if fetching the offers fails
     */
    public IngestionSummary run(Long searchProcessId) {
        return run(searchProcessId, () -> true);
    }

    /**
     * Same as {@link #run(Long)}, but the run uses one of the user's immediate ingestions
     * (see {@link ImmediateIngestionRateLimiter}). It is used only when the run would fetch offers, and it counts even
     * if fetching or scoring then fails. Without one left, nothing is ingested.
     */
    public IngestionSummary runImmediate(Long searchProcessId, Long userId) {
        return run(searchProcessId, () -> {
            if (immediateIngestionRateLimiter.tryAcquire(userId)) {
                return true;
            }
            log.info("Search process {} not ingested immediately: user {} reached the daily limit", searchProcessId,
                    userId);
            return false;
        });
    }

    private IngestionSummary run(Long searchProcessId, BooleanSupplier quota) {
        if (!runningProcessIds.add(searchProcessId)) {
            log.info("Search process {} not ingested: its ingestion is already running", searchProcessId);
            return NOTHING_INGESTED;
        }
        try {
            return ingest(searchProcessId, quota);
        } finally {
            runningProcessIds.remove(searchProcessId);
        }
    }

    private IngestionSummary ingest(Long searchProcessId, BooleanSupplier quota) {
        Optional<SearchProcessCurrentState> state = searchProcessApi.findCurrentStateById(searchProcessId);
        if (state.isEmpty() || !state.get().active() || state.get().currentConfigurationId() == null) {
            log.info("Search process {} not ingested: it does not exist, is paused or has no configuration",
                    searchProcessId);
            return NOTHING_INGESTED;
        }
        Long configurationId = state.get().currentConfigurationId();
        Optional<ConfigurationCriteria> criteria = configurationApi.findCriteriaById(configurationId);
        if (criteria.isEmpty()) {
            log.info("Search process {} not ingested: configuration {} does not exist", searchProcessId,
                    configurationId);
            return NOTHING_INGESTED;
        }
        if (!quota.getAsBoolean()) {
            return NOTHING_INGESTED;
        }
        ScoringCriteria scoringCriteria = offerEvaluator.toScoringCriteria(criteria.get());
        List<GetOnBoardJob> fetched = getOnBoardClient.fetchOffers(searchMapper.toSearches(
                criteria.get().jobPosition(), criteria.get().location(),
                criteria.get().workMode() == ConfigurationWorkMode.REMOTE));
        // The work mode is a hard requirement: other offers are dropped before they count toward the cap.
        WorkMode requiredWorkMode = scoringCriteria.workMode();
        List<GetOnBoardJob> jobs = requiredWorkMode == null ? fetched : fetched.stream()
                .filter(job -> jobMapper.toWorkMode(job) == requiredWorkMode)
                .toList();

        int evaluated = 0;
        int skipped = 0;
        int failed = 0;
        int sentToLlm = 0;
        for (int i = 0; i < jobs.size() && sentToLlm < properties.maxOffersPerRun(); i++) {
            GetOnBoardJob job = jobs.get(i);
            try {
                Offer offer = jobMapper.toOffer(job);
                // publication_date is NOT NULL in the database.
                if (offer.getPublicationDate() == null) {
                    log.warn("Offer {} skipped: it has no publication date", offer.getUrl());
                    skipped++;
                    continue;
                }
                Optional<Offer> existing = offerRepository.findByUrl(offer.getUrl());
                // An offer whose evaluation failed has no saved evaluation, so a later run tries it again.
                if (existing.isPresent() && searchProcessOfferRepository.findEvaluatedOfferId(
                        searchProcessId, existing.get().getPublicId()).isPresent()) {
                    skipped++;
                    continue;
                }
                sentToLlm++;
                try {
                    Offer storedOffer = existing.orElseGet(() -> normalizeAndSave(offer, job));
                    offerEvaluator.evaluate(searchProcessId, storedOffer, configurationId, scoringCriteria);
                    evaluated++;
                } catch (LlmClientException e) {
                    log.warn("Offer {} not evaluated for search process {}: LLM call failed", offer.getUrl(),
                            searchProcessId, e);
                    failed++;
                }
                boolean moreOffersToProcess = i < jobs.size() - 1 && sentToLlm < properties.maxOffersPerRun();
                if (moreOffersToProcess && !pauseBetweenOffers()) {
                    break;
                }
            } catch (RuntimeException e) {
                log.error("Job {} not processed for search process {}: unexpected error", job.id(),
                        searchProcessId, e);
                failed++;
            }
        }
        return new IngestionSummary(fetched.size(), evaluated, skipped, failed);
    }

    private Offer normalizeAndSave(Offer offer, GetOnBoardJob job) {
        offerNormalizer.normalize(offer, jobMapper.toNormalizationHints(job));
        return offerRepository.save(offer);
    }

    /**
     * @return false when the thread was interrupted, so the run stops with what it has so far
     */
    private boolean pauseBetweenOffers() {
        try {
            Thread.sleep(properties.delayBetweenOffers());
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("Ingestion interrupted while waiting between offers");
            return false;
        }
    }
}
