package com.joblens.offer.domain.normalization;

import java.util.List;

/**
 * Values given by the job platform that help to complete an offer.
 *
 * @param seniority nullable
 * @param countries never null; real countries only
 * @param regions   never null; region names, such as "South America"
 */
public record NormalizationHints(String seniority, List<String> countries, List<String> regions) {

    public NormalizationHints {
        countries = countries == null ? List.of() : List.copyOf(countries);
        regions = regions == null ? List.of() : List.copyOf(regions);
    }
}
