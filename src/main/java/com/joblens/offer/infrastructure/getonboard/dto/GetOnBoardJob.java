package com.joblens.offer.infrastructure.getonboard.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * Raw Get on Board job (JSON:API resource). Mirrors only the fields JobLens uses.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record GetOnBoardJob(
        String id,
        Attributes attributes,
        Links links
) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Attributes(
            String title,
            String description,
            String projects,
            String functions,
            String benefits,
            String desirable,
            @JsonProperty("remote_modality") String remoteModality,
            List<String> countries,
            /** Epoch seconds. */
            @JsonProperty("published_at") Long publishedAt,
            ToOne seniority,
            ToMany tags,
            ToOne company,
            /** Countries where a remote_local offer can be done. */
            @JsonProperty("location_tenants") ToMany locationTenants,
            /** Regions where a remote_local offer can be done. */
            @JsonProperty("location_regions") ToMany locationRegions
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Links(
            @JsonProperty("public_url") String publicUrl
    ) {
    }

    /**
     * Expanded single relationship: {@code {"data": {"attributes": {"name": ...}}}}.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ToOne(NamedResource data) {
    }

    /**
     * Expanded list relationship: {@code {"data": [{"attributes": {"name": ...}}]}}.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ToMany(List<NamedResource> data) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record NamedResource(NamedAttributes attributes) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record NamedAttributes(String name) {
    }
}
