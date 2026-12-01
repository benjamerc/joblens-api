package com.joblens.offer.domain.service;

import com.joblens.offer.api.OfferApi;
import com.joblens.offer.api.OfferData;
import com.joblens.offer.api.OfferWorkMode;
import com.joblens.offer.domain.entity.Offer;
import com.joblens.offer.domain.entity.WorkMode;
import com.joblens.offer.domain.repository.FavouriteOfferRepository;
import com.joblens.offer.domain.repository.OfferRepository;
import com.joblens.offer.domain.repository.SearchProcessOfferRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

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
    private final OfferRepository offerRepository;

    @Override
    @Transactional
    public void deleteAllForSearchProcesses(Collection<Long> searchProcessIds) {
        favouriteOfferRepository.deleteAllBySearchProcessIds(searchProcessIds);
        searchProcessOfferRepository.deleteAllBySearchProcessIds(searchProcessIds);
    }

    @Override
    public Optional<OfferData> findEvaluatedOffer(Long searchProcessId, UUID offerPublicId) {
        return offerRepository.findEvaluatedBySearchProcessIdAndPublicId(searchProcessId, offerPublicId)
                .map(this::toOfferData);
    }

    private OfferData toOfferData(Offer offer) {
        return new OfferData(
                offer.getId(),
                offer.getTitle(),
                offer.getDescription(),
                offer.getTechnologies(),
                offer.getExperience(),
                offer.getLocation(),
                toOfferWorkMode(offer.getWorkMode()),
                offer.getAdvertiser());
    }

    private OfferWorkMode toOfferWorkMode(WorkMode workMode) {
        return switch (workMode) {
            case REMOTE -> OfferWorkMode.REMOTE;
            case HYBRID -> OfferWorkMode.HYBRID;
            case ONSITE -> OfferWorkMode.ONSITE;
            case UNKNOWN -> OfferWorkMode.UNKNOWN;
        };
    }
}
