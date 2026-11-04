package com.joblens.offer.domain.service;

import com.joblens.authentication.api.AuthenticatedUser;
import com.joblens.offer.domain.exception.SearchProcessForOfferNotFoundException;
import com.joblens.offer.domain.repository.SearchProcessOfferRepository;
import com.joblens.offer.web.dto.response.OfferSummaryResponse;
import com.joblens.searchprocess.api.SearchProcessApi;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class OfferService {

    private final SearchProcessOfferRepository searchProcessOfferRepository;
    private final SearchProcessApi searchProcessApi;
    private final OfferMapper offerMapper;

    public List<OfferSummaryResponse> list(AuthenticatedUser authenticatedUser, UUID searchProcessPublicId) {
        Long searchProcessId = searchProcessApi
                .findOwnedSearchProcessIdByUser(searchProcessPublicId, authenticatedUser.id())
                .orElseThrow(SearchProcessForOfferNotFoundException::new);
        return searchProcessOfferRepository.findLatestBySearchProcessIdOrderByCreatedAtDesc(searchProcessId).stream()
                .map(row -> offerMapper.toSummary(row.offer(), row.searchProcessOffer()))
                .toList();
    }
}
