package com.joblens.offer.domain.normalization;

import java.util.List;

/**
 * Values given by the job platform that help to complete an offer.
 *
 * @param seniority nullable
 * @param countries never null; real countries only
 */
public record NormalizationHints(String seniority, List<String> countries) {

    public NormalizationHints {
        countries = countries == null ? List.of() : List.copyOf(countries);
    }
}
