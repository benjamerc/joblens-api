package com.joblens.offer.api;

/**
 * Work mode of an offer, visible to other modules. Mirrors the domain WorkMode, which stays internal to the offer
 * module.
 */
public enum OfferWorkMode {
    REMOTE,
    HYBRID,
    ONSITE,
    UNKNOWN
}
