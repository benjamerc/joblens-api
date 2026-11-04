package com.joblens.offer.domain.service;

import com.joblens.authentication.api.AuthenticatedUser;
import com.joblens.configuration.api.ConfigurationApi;
import com.joblens.configuration.api.ConfigurationReference;
import com.joblens.offer.domain.exception.SearchProcessForOfferNotFoundException;
import com.joblens.offer.domain.repository.SearchProcessOfferRepository;
import com.joblens.offer.domain.repository.SearchProcessOfferRow;
import com.joblens.offer.web.dto.response.OfferSummaryResponse;
import com.joblens.searchprocess.api.SearchProcessApi;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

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
}
