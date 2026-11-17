/**
 * Client for the public API of Get on Board ({@code https://www.getonbrd.com/api/v0/}). It only fetches raw
 * offers: cleaning the HTML, mapping to Offer, scoring and persistence happen elsewhere.
 *
 * <h2>Flow</h2>
 * <ol>
 *   <li>The caller passes the values of a search configuration (job position, free-text location and a flag
 *       meaning "the user wants remote work") to {@link GetOnBoardSearchMapper#toSearches}. Translating the
 *       configuration work mode to that flag is the caller's job ({@code REMOTE -> true}, any other value
 *       {@code -> false}).</li>
 *   <li>The mapper builds one or two {@link GetOnBoardSearch}. {@link CountryCodeResolver} turns the free-text
 *       location into a country code.</li>
 *   <li>{@link GetOnBoardClient#fetchOffers} runs each search ({@link GetOnBoardClient#fetchPages} -&gt;
 *       {@link GetOnBoardClient#fetchPage}), waits the configured page delay between pages and between searches,
 *       merges the results and removes duplicates by job id (the first occurrence wins).</li>
 *   <li>Responses are deserialized into
 *       {@link com.joblens.offer.infrastructure.getonboard.dto.GetOnBoardSearchResponse GetOnBoardSearchResponse}
 *       and {@link com.joblens.offer.infrastructure.getonboard.dto.GetOnBoardJob GetOnBoardJob} ({@code dto}
 *       package): the raw shape of the API, with no logic.</li>
 *   <li>Any failure (HTTP error, timeout, unreadable body, interruption) is thrown as
 *       {@link com.joblens.offer.domain.exception.GetOnBoardClientException GetOnBoardClientException}, an
 *       unchecked exception.</li>
 * </ol>
 *
 * <h2>Configuration</h2>
 * <p>{@link GetOnBoardProperties} binds {@code app.offer.getonboard.*} from {@code application.yaml} and is
 * validated at startup (base URL, timeouts, max pages, page size, page delay). {@link GetOnBoardConfig} builds the
 * RestClient with the base URL, the connect and read timeouts and the Accept header.
 *
 * <h2>How a search is built</h2>
 * <ul>
 *   <li>query = the job position. Technologies, excluded keywords, experience and the rest of the configuration
 *       are NOT sent to the API; they are used later for scoring.</li>
 *   <li>country code = resolved from the location: the text is split by commas, the parts are checked from last
 *       to first, country names in Spanish or English are accepted, accents and case are ignored. If no country
 *       is recognized, no {@code country_code} is sent.</li>
 *   <li>The mapper only ever builds {@code remote=true}. When the user wants remote work and a country was
 *       resolved, two searches are made (by country, and by {@code remote=true}) because the API rejects both
 *       parameters together; the results are merged by {@code fetchOffers}.</li>
 * </ul>
 *
 * <h2>API contract (verified against the real API)</h2>
 * <ul>
 *   <li>{@code GET /search/jobs} with {@code query}, {@code remote}, {@code country_code}, {@code expand[]}
 *       ({@code company}, {@code tags}, {@code seniority}), {@code page} (starts at 1) and {@code per_page}
 *       (maximum 120).</li>
 *   <li>{@code remote} and {@code country_code} in the same request return HTTP 422 ("Localization
 *       conflict").</li>
 *   <li>{@code remote=true} returns only fully remote offers ({@code remote_modality} {@code fully_remote}).
 *       {@code country_code=xx} returns the offers of that country plus the {@code remote_local} offers that
 *       accept it.</li>
 *   <li>There is no filter by work modality, seniority or salary: {@code remote_modality=hybrid} and
 *       {@code remote=false} are ignored (no error), so hybrid and onsite offers are told apart by each offer's
 *       {@code remote_modality} ({@code fully_remote}, {@code remote_local}, {@code hybrid}, {@code no_remote})
 *       and by scoring.</li>
 *   <li>Remote offers ({@code fully_remote} and {@code remote_local}) come with a generic, localized value in
 *       {@code countries} instead of the real countries: {@code ["Remote"]} when requested by this client,
 *       {@code ["Remoto"]} when requested from a Spanish browser. It does not identify the work modality and must
 *       not be compared against. The countries where a {@code remote_local} offer can really be done appear only
 *       in the offer text.</li>
 *   <li>Response: {@code {"data": [jobs], "meta": {"page", "per_page", "total_pages"}}}. Each job has
 *       {@code id}, {@code type}, {@code attributes} and {@code links.public_url}. {@code seniority} and
 *       {@code company} are shaped as {@code {"data": {"attributes": {"name"}}}}, {@code tags} as
 *       {@code {"data": [{"attributes": {"name"}}]}}; {@code data} can be null.</li>
 *   <li>{@code description}, {@code projects}, {@code functions}, {@code benefits} and {@code desirable} are
 *       HTML. {@code published_at} is in Unix seconds.</li>
 *   <li>No rate limit is documented; the client waits between requests anyway.</li>
 * </ul>
 */
package com.joblens.offer.infrastructure.getonboard;
