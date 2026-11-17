package com.joblens.offer.infrastructure.getonboard;

public record GetOnBoardSearch(String query, Boolean remote, String countryCode) {

    public GetOnBoardSearch {
        if (query == null || query.isBlank()) {
            throw new IllegalArgumentException("query must not be blank");
        }
        if (remote != null && countryCode != null && !countryCode.isBlank()) {
            throw new IllegalArgumentException("remote and countryCode cannot both be set");
        }
    }
}
