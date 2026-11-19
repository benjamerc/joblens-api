package com.joblens.offer.domain.scoring;

/**
 * How well an offer matches a search.
 *
 * @param score         0-100
 * @param justification short text in Spanish explaining the score
 */
public record OfferScore(int score, String justification) {
}
