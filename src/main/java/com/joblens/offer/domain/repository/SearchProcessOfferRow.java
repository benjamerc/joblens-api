package com.joblens.offer.domain.repository;

import com.joblens.offer.domain.entity.Offer;
import com.joblens.offer.domain.entity.SearchProcessOffer;

/**
 * Row that represents an offer within a search process, together with its most recent
 * evaluation ({@link SearchProcessOffer}). It also indicates whether the offer is marked as
 * favourite or not in that search process.
 *
 * @param offer              the offer itself
 * @param searchProcessOffer the most recent link between the search process and the offer (evaluation)
 * @param favourite          whether the offer is marked as favourite in this search process
 */
public record SearchProcessOfferRow(Offer offer, SearchProcessOffer searchProcessOffer, boolean favourite) {
}
