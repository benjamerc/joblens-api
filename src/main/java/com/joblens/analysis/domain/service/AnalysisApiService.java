package com.joblens.analysis.domain.service;

import com.joblens.analysis.api.AnalysisApi;
import com.joblens.analysis.domain.repository.AnalysisRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;

/**
 * Implementation of AnalysisApi, the entry point other modules use to manage analysis data.
 * <p>
 * The searchprocess module depends on AnalysisApi, so this class must depend only on repositories,
 * never on SearchProcessApi or on a service that does, to avoid a circular dependency.
 */
@Service
@RequiredArgsConstructor
public class AnalysisApiService implements AnalysisApi {

    private final AnalysisRepository analysisRepository;

    @Override
    @Transactional
    public void deleteAllForSearchProcesses(Collection<Long> searchProcessIds) {
        analysisRepository.deleteAllBySearchProcessIds(searchProcessIds);
    }

    @Override
    @Transactional
    public void deleteAllForOffers(Collection<Long> offerIds) {
        analysisRepository.deleteAllByOfferIds(offerIds);
    }
}
