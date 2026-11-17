package com.joblens.offer.infrastructure.getonboard.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * Raw response of {@code GET /search/jobs}.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record GetOnBoardSearchResponse(
        List<GetOnBoardJob> data,
        Meta meta
) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Meta(
            int page,
            @JsonProperty("per_page") int perPage,
            @JsonProperty("total_pages") int totalPages
    ) {
    }
}
