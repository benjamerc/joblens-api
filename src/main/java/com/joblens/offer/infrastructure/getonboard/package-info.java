/**
 * Client for the public API of Get on Board ({@code https://www.getonbrd.com/api/v0/}). It fetches raw offers,
 * cleans their HTML and maps each job to an
 * {@link com.joblens.offer.domain.entity.Offer Offer}. {@link GetOnBoardIngestionService} orchestrates fetching,
 * normalizing, scoring and saving; normalizing and scoring go through the domain ports
 * {@link com.joblens.offer.domain.normalization.OfferNormalizer OfferNormalizer} and
 * {@link com.joblens.offer.domain.scoring.OfferScorer OfferScorer}.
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
 *   <li>{@link GetOnBoardJobMapper#toOffer} turns each job into an unsaved
 *       {@link com.joblens.offer.domain.entity.Offer Offer}, using {@link HtmlCleaner} for the HTML fields.</li>
 * </ol>
 *
 * <h2>Ingestion</h2>
 * <ul>
 *   <li>{@link GetOnBoardIngestionService#run} works on one search process: if it is active and has a current
 *       configuration, it builds the searches from that configuration, fetches the jobs, drops those whose work
 *       mode differs from the configuration's (when it has one; dropped jobs are not counted as evaluated,
 *       skipped or failed and do not use up the cap) and handles each remaining one in order. A new offer is
 *       normalized and saved; then the offer is scored and its evaluation is saved with the current
 *       configuration id. It returns an {@link IngestionSummary}.</li>
 *   <li>An offer the process already evaluated, under any configuration, is skipped: it is never normalized or
 *       scored again. An existing offer the process never evaluated is reused without normalizing it again.</li>
 *   <li>Offers without a publication date are skipped. A failure in one offer (an LLM error or any other
 *       runtime exception) is logged and counted, and the run goes on with the next one. A failure fetching from
 *       Get on Board is thrown.</li>
 *   <li>{@link IngestionProperties} caps how many offers one run sends to the LLM and sets the wait after each
 *       of them. A run is not transactional: each save commits on its own.</li>
 *   <li>A run for a process whose run is already in progress returns an all-zero summary at once.</li>
 *   <li>Two triggers: {@link GetOnBoardIngestionListener} runs it in the background after the commit of
 *       {@link com.joblens.searchprocess.api.SearchProcessActivated SearchProcessActivated}, and
 *       {@link GetOnBoardIngestionScheduler} runs every active process, one after another, every interval after
 *       an initial delay. Both exist only when {@code app.offer.ingestion.enabled} is true;
 *       {@link IngestionConfig} enables async execution and scheduling.</li>
 * </ul>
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
 * <h2>How a job is mapped to an Offer</h2>
 * <ul>
 *   <li>{@link HtmlCleaner} turns HTML into plain text: {@code <br>} and the end of {@code <p>}, {@code <li>} and
 *       headings become line breaks, the end of a {@code <div>} too but only when the current line already has
 *       text (so nested divs do not create blank lines), list items start with {@code "- "}, entities are decoded,
 *       repeated blank lines are collapsed and the result is trimmed. Null or blank HTML gives an empty string.</li>
 *   <li>Fields filled from code: title, description, url ({@code links.public_url}), technologies (tag names
 *       joined with {@code ", "}, empty if there are no tags), work mode, job platform (always
 *       {@code "Get on Board"}), advertiser (company name, {@code "Unknown"} if missing) and publication date
 *       ({@code published_at}, null if missing).</li>
 *   <li>Work mode comes from {@code remote_modality}: {@code fully_remote} and {@code remote_local} -&gt;
 *       {@code REMOTE}, {@code hybrid} -&gt; {@code HYBRID}, {@code no_remote} -&gt; {@code ONSITE}, null or any
 *       other value -&gt; {@code UNKNOWN}.</li>
 *   <li>description = {@code description}, {@code functions} and {@code desirable}, in that order, each one
 *       cleaned; empty parts are skipped and the rest are joined with one blank line, with no labels.
 *       {@code projects} and {@code benefits} are left out.</li>
 *   <li>experience and location are left null: a later step fills each one only when the offer text or the
 *       hints state it; otherwise it stays null.
 *       {@link GetOnBoardJobMapper#toNormalizationHints} gives that step the platform-neutral
 *       {@link com.joblens.offer.domain.normalization.NormalizationHints NormalizationHints}: the seniority name,
 *       the countries (from {@code countries} and {@code location_tenants}, without duplicates and without
 *       Get on Board's {@code "Remote"} pseudo-country, see the API contract below) and the region names from
 *       {@code location_regions}.</li>
 *   <li>Null relationships and null optional fields never make the mapping fail.</li>
 * </ul>
 *
 * <h2>API contract (verified against the real API)</h2>
 * <ul>
 *   <li>{@code GET /search/jobs} with {@code query}, {@code remote}, {@code country_code}, {@code expand[]}
 *       ({@code company}, {@code tags}, {@code seniority}, {@code location_tenants}, {@code location_regions}),
 *       {@code page} (starts at 1) and {@code per_page}
 *       (maximum 120).</li>
 *   <li>{@code remote} and {@code country_code} in the same request return HTTP 422 ("Localization
 *       conflict").</li>
 *   <li>{@code remote=true} returns only fully remote offers ({@code remote_modality} {@code fully_remote}).
 *       {@code country_code=xx} returns the offers of that country plus the {@code remote_local} offers that
 *       accept it.</li>
 *   <li>There is no filter by work modality, seniority or salary: {@code remote_modality=hybrid} and
 *       {@code remote=false} are ignored (no error), so hybrid and onsite offers are told apart by each offer's
 *       {@code remote_modality} ({@code fully_remote}, {@code remote_local}, {@code hybrid}, {@code no_remote}),
 *       which the ingestion compares with the configuration's work mode.</li>
 *   <li>Remote offers ({@code fully_remote} and {@code remote_local}) come with a generic, localized value in
 *       {@code countries} instead of the real countries: {@code ["Remote"]} when requested by this client,
 *       {@code ["Remoto"]} when requested from a Spanish browser. It does not identify the work modality and must
 *       not be compared against. The countries and regions where a {@code remote_local} offer can really be done
 *       come in {@code location_tenants} (countries) and {@code location_regions} (regions), with English names;
 *       both are empty for {@code fully_remote} offers. Not expanded, they are bare numeric ids that
 *       {@code /countries} and {@code /regions} cannot resolve, because those lists use text ids.</li>
 *   <li>Response: {@code {"data": [jobs], "meta": {"page", "per_page", "total_pages"}}}. Each job has
 *       {@code id}, {@code type}, {@code attributes} and {@code links.public_url}. {@code seniority} and
 *       {@code company} are shaped as {@code {"data": {"attributes": {"name"}}}}; {@code tags},
 *       {@code location_tenants} and {@code location_regions} as {@code {"data": [{"attributes": {"name"}}]}};
 *       {@code data} can be null.</li>
 *   <li>{@code description}, {@code projects}, {@code functions}, {@code benefits} and {@code desirable} are
 *       HTML. {@code published_at} is in Unix seconds.</li>
 *   <li>No rate limit is documented; the client waits between requests anyway.</li>
 * </ul>
 */
package com.joblens.offer.infrastructure.getonboard;
