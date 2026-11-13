package com.joblens.offer.domain.service;

import com.joblens.offer.api.OfferApi;
import com.joblens.offer.domain.repository.FavouriteOfferRepository;
import com.joblens.offer.domain.repository.SearchProcessOfferRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;

/**
 * Implementation of OfferApi, the entry point other modules use to manage offer data.
 * <p>
 * It is a separate class, and not part of OfferService or FavouriteOfferService, to avoid a circular
 * dependency: those services depend on SearchProcessApi, and the searchprocess module depends on
 * OfferApi. For that reason this class must depend only on repositories, never on SearchProcessApi,
 * OfferService or FavouriteOfferService.
 */
@Service
@RequiredArgsConstructor
public class OfferApiService implements OfferApi {

    private final FavouriteOfferRepository favouriteOfferRepository;
    private final SearchProcessOfferRepository searchProcessOfferRepository;

    @Override
    @Transactional
    public void deleteAllForSearchProcesses(Collection<Long> searchProcessIds) {
        favouriteOfferRepository.deleteAllBySearchProcessIds(searchProcessIds);
        searchProcessOfferRepository.deleteAllBySearchProcessIds(searchProcessIds);
    }
}
