package com.joblens.offer.domain.repository;

import com.joblens.offer.domain.entity.Offer;
import com.joblens.offer.domain.entity.SearchProcessOffer;

public record SearchProcessOfferRow(Offer offer, SearchProcessOffer searchProcessOffer) {
}
