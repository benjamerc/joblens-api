package com.joblens.offer.domain.service;

import com.joblens.authentication.api.AuthenticatedUser;
import com.joblens.configuration.api.ConfigurationApi;
import com.joblens.configuration.api.ConfigurationReference;
import com.joblens.offer.domain.exception.OfferNotFoundException;
import com.joblens.offer.domain.exception.SearchProcessForOfferNotFoundException;
import com.joblens.offer.domain.repository.SearchProcessOfferRepository;
import com.joblens.offer.domain.repository.SearchProcessOfferRow;
import com.joblens.offer.web.dto.response.OfferDetailResponse;
import com.joblens.offer.web.dto.response.OfferEvaluationResponse;
import com.joblens.offer.web.dto.response.OfferSummaryResponse;
import com.joblens.searchprocess.api.SearchProcessApi;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class OfferService {

    private final SearchProcessOfferRepository searchProcessOfferRepository;
    private final SearchProcessApi searchProcessApi;
    private final ConfigurationApi configurationApi;
    private final OfferMapper offerMapper;

    /**
     * Returns the offers of a search process, newest first. Each offer appears once, with its
     * latest evaluation and the configuration it was evaluated with.
     *
     * @throws SearchProcessForOfferNotFoundException if the process is not found or not owned by the user
     */
    public List<OfferSummaryResponse> list(AuthenticatedUser authenticatedUser, UUID searchProcessPublicId) {
        Long searchProcessId = searchProcessApi
                .findOwnedSearchProcessIdByUser(searchProcessPublicId, authenticatedUser.id())
                .orElseThrow(SearchProcessForOfferNotFoundException::new);
        List<SearchProcessOfferRow> rows =
                searchProcessOfferRepository.findLatestBySearchProcessIdOrderByCreatedAtDesc(searchProcessId);
        Set<Long> configurationIds = rows.stream()
                .map(row -> row.searchProcessOffer().getId().getConfigurationId())
                .collect(Collectors.toSet());
        Map<Long, ConfigurationReference> configurations = configurationApi.findReferencesByIds(configurationIds);
        return rows.stream()
                .map(row -> offerMapper.toSummary(row.offer(), row.searchProcessOffer(),
                        configurations.get(row.searchProcessOffer().getId().getConfigurationId())))
                .toList();
    }

    /**
     * Returns the offer with its current evaluation and the history of its evaluations in the
     * search process, newest first. Marks the current evaluation as read.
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
                configurations.get(current.searchProcessOffer().getId().getConfigurationId()), evaluations);
    }
}
