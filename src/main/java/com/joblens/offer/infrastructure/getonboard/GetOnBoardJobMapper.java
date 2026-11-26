package com.joblens.offer.infrastructure.getonboard;

import com.joblens.offer.domain.entity.Offer;
import com.joblens.offer.domain.entity.WorkMode;
import com.joblens.offer.domain.normalization.NormalizationHints;
import com.joblens.offer.infrastructure.getonboard.dto.GetOnBoardJob;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Component
public class GetOnBoardJobMapper {

    static final String JOB_PLATFORM = "Get on Board";
    static final String UNKNOWN_ADVERTISER = "Unknown";
    // Generic value Get on Board puts in countries for remote offers; it is not a country.
    static final String REMOTE_COUNTRY = "Remote";

    public Offer toOffer(GetOnBoardJob job) {
        GetOnBoardJob.Attributes attributes = job.attributes();
        // experience and location are left null here: the normalizer fills each one from the offer text only
        // when the text states it; otherwise it stays null.
        return new Offer(
                attributes.title(),
                toDescription(attributes),
                job.links().publicUrl(),
                toTechnologies(attributes.tags()),
                null,
                null,
                toWorkMode(attributes.remoteModality()),
                JOB_PLATFORM,
                toAdvertiser(attributes.company()),
                toPublicationDate(attributes.publishedAt()));
    }

    public NormalizationHints toNormalizationHints(GetOnBoardJob job) {
        GetOnBoardJob.Attributes attributes = job == null ? null : job.attributes();
        if (attributes == null) {
            return new NormalizationHints(null, List.of(), List.of());
        }
        GetOnBoardJob.ToOne seniority = attributes.seniority();
        String seniorityName = seniority == null ? null : nameOf(seniority.data());
        // The countries a remote_local offer accepts come only in location_tenants.
        Stream<String> platformCountries = attributes.countries() == null
                ? Stream.empty()
                : attributes.countries().stream();
        List<String> countries = Stream.concat(platformCountries, namesOf(attributes.locationTenants()).stream())
                .filter(Objects::nonNull)
                .map(String::strip)
                .filter(country -> !country.isEmpty())
                .filter(country -> !country.equalsIgnoreCase(REMOTE_COUNTRY))
                .distinct()
                .toList();
        return new NormalizationHints(
                seniorityName == null || seniorityName.isBlank() ? null : seniorityName.strip(),
                countries,
                namesOf(attributes.locationRegions()));
    }

    private static List<String> namesOf(GetOnBoardJob.ToMany relationship) {
        if (relationship == null || relationship.data() == null) {
            return List.of();
        }
        return relationship.data().stream()
                .map(GetOnBoardJobMapper::nameOf)
                .filter(Objects::nonNull)
                .map(String::strip)
                .filter(name -> !name.isEmpty())
                .distinct()
                .toList();
    }

    private String toDescription(GetOnBoardJob.Attributes attributes) {
        // projects and benefits are left out.
        return Stream.of(attributes.description(), attributes.functions(), attributes.desirable())
                .map(HtmlCleaner::clean)
                .filter(part -> !part.isEmpty())
                .collect(Collectors.joining("\n\n"));
    }

    private String toTechnologies(GetOnBoardJob.ToMany tags) {
        if (tags == null || tags.data() == null) {
            return "";
        }
        return tags.data().stream()
                .map(GetOnBoardJobMapper::nameOf)
                .filter(Objects::nonNull)
                .map(String::strip)
                .filter(name -> !name.isEmpty())
                .collect(Collectors.joining(", "));
    }

    /**
     * Returns the work mode {@link #toOffer} gives the job, without mapping the rest; UNKNOWN when the job has no
     * attributes.
     */
    public WorkMode toWorkMode(GetOnBoardJob job) {
        GetOnBoardJob.Attributes attributes = job == null ? null : job.attributes();
        return toWorkMode(attributes == null ? null : attributes.remoteModality());
    }

    private WorkMode toWorkMode(String remoteModality) {
        return switch (remoteModality) {
            case "fully_remote", "remote_local" -> WorkMode.REMOTE;
            case "hybrid" -> WorkMode.HYBRID;
            case "no_remote" -> WorkMode.ONSITE;
            case null, default -> WorkMode.UNKNOWN;
        };
    }

    private String toAdvertiser(GetOnBoardJob.ToOne company) {
        String name = company == null ? null : nameOf(company.data());
        return name == null || name.isBlank() ? UNKNOWN_ADVERTISER : name.strip();
    }

    private Instant toPublicationDate(Long publishedAt) {
        return publishedAt == null ? null : Instant.ofEpochSecond(publishedAt);
    }

    private static String nameOf(GetOnBoardJob.NamedResource resource) {
        return resource == null || resource.attributes() == null ? null : resource.attributes().name();
    }
}
