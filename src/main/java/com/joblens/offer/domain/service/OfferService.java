package com.joblens.offer.domain.service;

import com.joblens.authentication.api.AuthenticatedUser;
import com.joblens.configuration.api.ConfigurationApi;
import com.joblens.configuration.api.ConfigurationReference;
import com.joblens.infrastructure.web.PageResponse;
import com.joblens.offer.domain.exception.OfferNotFoundException;
import com.joblens.offer.domain.exception.SearchProcessForOfferNotFoundException;
import com.joblens.offer.domain.repository.SearchProcessOfferRepository;
import com.joblens.offer.domain.repository.SearchProcessOfferRow;
import com.joblens.offer.web.dto.response.OfferDetailResponse;
import com.joblens.offer.web.dto.response.OfferEvaluationResponse;
import com.joblens.offer.web.dto.response.OfferSummaryResponse;
import com.joblens.searchprocess.api.SearchProcessApi;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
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
}
