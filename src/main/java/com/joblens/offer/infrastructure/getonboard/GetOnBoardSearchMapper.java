package com.joblens.offer.infrastructure.getonboard;

import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class GetOnBoardSearchMapper {

    public List<GetOnBoardSearch> toSearches(String jobPosition, String location, boolean remote) {
        String query = jobPosition == null ? null : jobPosition.strip();
        String countryCode = CountryCodeResolver.resolve(location).orElse(null);
        if (!remote) {
            return List.of(new GetOnBoardSearch(query, null, countryCode));
        }
        if (countryCode == null) {
            return List.of(new GetOnBoardSearch(query, true, null));
        }
        // Get on Board rejects remote and country_code in the same request (HTTP 422), so a remote search
        // with a country needs two requests: one by country (includes remote offers that accept it) and
        // one by remote=true (fully remote offers). fetchOffers merges both and removes duplicates.
        return List.of(new GetOnBoardSearch(query, null, countryCode), new GetOnBoardSearch(query, true, null));
    }
}
