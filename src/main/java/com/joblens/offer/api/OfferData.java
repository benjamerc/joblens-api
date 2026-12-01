package com.joblens.offer.api;

/**
 * The data of an offer that other modules may read, with its internal id. experience and location may be null.
 */
public record OfferData(Long id, String title, String description, String technologies, String experience,
                        String location, OfferWorkMode workMode, String advertiser) {
}
