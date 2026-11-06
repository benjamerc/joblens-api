package com.joblens.offer.domain.service;

import com.joblens.authentication.api.AuthenticatedUser;
import com.joblens.offer.domain.entity.FavouriteOffer;
import com.joblens.offer.domain.entity.FavouriteOfferId;
import com.joblens.offer.domain.exception.OfferNotFoundException;
import com.joblens.offer.domain.exception.SearchProcessForOfferNotFoundException;
import com.joblens.offer.domain.repository.FavouriteOfferRepository;
import com.joblens.offer.domain.repository.SearchProcessOfferRepository;
import com.joblens.searchprocess.api.SearchProcessApi;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class FavouriteOfferService {

    private final FavouriteOfferRepository favouriteOfferRepository;
    private final SearchProcessOfferRepository searchProcessOfferRepository;
    private final SearchProcessApi searchProcessApi;

    @Transactional
    public void add(AuthenticatedUser authenticatedUser, UUID searchProcessPublicId, UUID offerPublicId) {
        FavouriteOfferId id = resolveId(authenticatedUser, searchProcessPublicId, offerPublicId);
        if (!favouriteOfferRepository.existsById(id)) {
            favouriteOfferRepository.save(new FavouriteOffer(id.getSearchProcessId(), id.getOfferId()));
        }
    }

    @Transactional
    public void remove(AuthenticatedUser authenticatedUser, UUID searchProcessPublicId, UUID offerPublicId) {
        favouriteOfferRepository.deleteById(resolveId(authenticatedUser, searchProcessPublicId, offerPublicId));
    }

    private FavouriteOfferId resolveId(AuthenticatedUser authenticatedUser, UUID searchProcessPublicId,
                                       UUID offerPublicId) {
        Long searchProcessId = searchProcessApi
                .findOwnedSearchProcessIdByUser(searchProcessPublicId, authenticatedUser.id())
                .orElseThrow(SearchProcessForOfferNotFoundException::new);
        Long offerId = searchProcessOfferRepository
                .findEvaluatedOfferId(searchProcessId, offerPublicId)
                .orElseThrow(OfferNotFoundException::new);
        return new FavouriteOfferId(searchProcessId, offerId);
    }
}
