package com.joblens.offer.infrastructure.getonboard;

import com.joblens.offer.domain.exception.GetOnBoardClientException;
import com.joblens.offer.infrastructure.getonboard.dto.GetOnBoardJob;
import com.joblens.offer.infrastructure.getonboard.dto.GetOnBoardSearchResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Client for Get on Board's public API. Returns raw offers; no cleaning, scoring or persistence.
 */
@Component
@RequiredArgsConstructor
public class GetOnBoardClient {

    private static final String SEARCH_JOBS_PATH = "/search/jobs";
    private static final List<String> EXPANSIONS = List.of("company", "tags", "seniority", "location_tenants",
            "location_regions");

    private final RestClient restClient;
    private final GetOnBoardProperties properties;

    /**
     * Fetches one page of offers.
     *
     * @param remote      optional; not sent when null
     * @param countryCode optional; not sent when blank
     * @throws GetOnBoardClientException on a non-2xx response, a timeout or an unreadable body
     */
    GetOnBoardSearchResponse fetchPage(String query, Boolean remote, String countryCode, int page, int perPage) {
        GetOnBoardSearchResponse response;
        try {
            response = restClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path(SEARCH_JOBS_PATH)
                            .queryParam("query", query)
                            .queryParamIfPresent("remote", Optional.ofNullable(remote))
                            .queryParamIfPresent("country_code", Optional.ofNullable(countryCode).filter(code -> !code.isBlank()))
                            .queryParam("expand[]", EXPANSIONS.toArray())
                            .queryParam("page", page)
                            .queryParam("per_page", perPage)
                            .build())
                    .retrieve()
                    .body(GetOnBoardSearchResponse.class);
        } catch (RestClientException e) {
            throw new GetOnBoardClientException("Get on Board request failed for page " + page + ": " + e.getMessage(), e);
        }
        if (response == null || response.data() == null || response.meta() == null) {
            throw new GetOnBoardClientException("Get on Board returned an empty or incomplete body for page " + page);
        }
        return response;
    }

    /**
     * Fetches pages 1..n in a row, stopping at the last page reported by {@code meta.total_pages}
     * or at {@code maxPages}, whichever comes first. Waits the configured page delay (at least 1 second) between requests.
     *
     * @throws GetOnBoardClientException if any page fails; offers from earlier pages are discarded
     */
    List<GetOnBoardJob> fetchPages(String query, Boolean remote, String countryCode, int perPage, int maxPages) {
        List<GetOnBoardJob> jobs = new ArrayList<>();
        int page = 1;
        while (true) {
            GetOnBoardSearchResponse response = fetchPage(query, remote, countryCode, page, perPage);
            jobs.addAll(response.data());
            int lastPage = Math.min(response.meta().totalPages(), maxPages);
            if (page >= lastPage) {
                return jobs;
            }
            pauseBetweenPages();
            page++;
        }
    }

    /**
     * Fetches offers for each search in order, using the paging limits from the configuration, and waits the
     * configured page delay between searches. Merges the results without duplicates by job id, keeping the
     * first occurrence and the original order.
     *
     * @throws GetOnBoardClientException if any search fails; nothing partial is returned
     */
    public List<GetOnBoardJob> fetchOffers(List<GetOnBoardSearch> searches) {
        Map<String, GetOnBoardJob> jobsById = new LinkedHashMap<>();
        for (int i = 0; i < searches.size(); i++) {
            if (i > 0) {
                pauseBetweenPages();
            }
            GetOnBoardSearch search = searches.get(i);
            List<GetOnBoardJob> jobs = fetchPages(search.query(), search.remote(), search.countryCode(),
                    properties.perPage(), properties.maxPages());
            jobs.forEach(job -> jobsById.putIfAbsent(job.id(), job));
        }
        return List.copyOf(jobsById.values());
    }

    private void pauseBetweenPages() {
        try {
            Thread.sleep(properties.pageDelay());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new GetOnBoardClientException("Interrupted while waiting between Get on Board page requests", e);
        }
    }
}
