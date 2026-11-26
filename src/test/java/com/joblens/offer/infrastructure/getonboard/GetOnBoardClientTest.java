package com.joblens.offer.infrastructure.getonboard;

import com.joblens.offer.domain.exception.GetOnBoardClientException;
import com.joblens.offer.infrastructure.getonboard.dto.GetOnBoardJob;
import com.joblens.offer.infrastructure.getonboard.dto.GetOnBoardSearchResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpRequest;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.RequestMatcher;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class GetOnBoardClientTest {

    private static final String BASE_URL = "https://www.getonbrd.com/api/v0/";
    private static final String SEARCH_JOBS_PATH = "/api/v0/search/jobs";
    private static final Duration SHORT_PAGE_DELAY = Duration.ofMillis(5);

    private static final String SONDA_ID = "desarrollador-java-sonda-santiago";
    private static final String FORTY_TWO_LABS_ID = "back-end-developer-java-springboot-apigee-42labs-santiago";
    private static final String FACTOR_IT_ID = "desarrollador-a-backend-java-spring-boot-factor-it-remote";
    private static final String CI_CANADA_ID = "desarrollador-full-stack-java-ci-canada-remote";

    // What GetOnBoardSearchMapper builds for a remote search with a location in Argentina.
    private static final List<GetOnBoardSearch> COUNTRY_THEN_REMOTE = List.of(
            new GetOnBoardSearch("java", null, "ar"),
            new GetOnBoardSearch("java", true, null));

    // Trimmed copy of the real offer desarrollador-java-sonda-santiago, with only the mapped fields.
    private static final String SONDA_JOB = """
            {
              "id": "desarrollador-java-sonda-santiago",
              "type": "job",
              "attributes": {
                "title": "Desarrollador Java",
                "description": "<p>Título profesional de Ingeniería Civil Informática o equivalente.</p>",
                "projects": "<p>Amamos lo que hacemos y tenemos pasión por la innovación.</p>",
                "functions": "<p>Construir y mantener interfaces con React y servicios con Spring Boot.</p>",
                "benefits": "<p>Flexibilidad laboral y beneficios corporativos.</p>",
                "desirable": "<p>Experiencia con Docker / Kubernetes</p>",
                "remote_modality": "hybrid",
                "countries": ["Chile"],
                "published_at": 1793993376,
                "seniority": {"data": {"id": "3", "type": "seniority", "attributes": {"name": "Semi Senior"}}},
                "tags": {"data": [
                  {"id": "java", "type": "tag", "attributes": {"name": "Java"}},
                  {"id": "react", "type": "tag", "attributes": {"name": "React"}},
                  {"id": "spring-boot", "type": "tag", "attributes": {"name": "Spring Boot"}}
                ]},
                "company": {"data": {"id": "sonda", "type": "company", "attributes": {"name": "SONDA"}}}
              },
              "links": {"public_url": "https://www.getonbrd.com/jobs/desarrollador-java-sonda-santiago"}
            }
            """;

    private final RestClient.Builder restClientBuilder = RestClient.builder().baseUrl(BASE_URL);
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(restClientBuilder).build();
    private final GetOnBoardClient client = clientWith(properties(SHORT_PAGE_DELAY));

    // fetchPage: request

    @Test
    void fetchPage_anySearch_sendsGetToSearchJobsWithQueryPagingAndExpansions() {
        server.expect(method(GET))
                .andExpect(path(SEARCH_JOBS_PATH))
                .andExpect(request -> {
                    MultiValueMap<String, String> params = queryParams(request);
                    assertThat(params.get("query")).containsExactly("java");
                    assertThat(params.get("page")).containsExactly("2");
                    assertThat(params.get("per_page")).containsExactly("10");
                    assertThat(params.get("expand[]")).containsExactly("company", "tags", "seniority",
                            "location_tenants", "location_regions");
                })
                .andRespond(withSuccess(page(2, 10, 2, SONDA_JOB), MediaType.APPLICATION_JSON));

        client.fetchPage("java", null, "ar", 2, 10);

        server.verify();
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void fetchPage_remoteNotNull_sendsRemote(boolean remote) {
        server.expect(queryParam("remote", String.valueOf(remote)))
                .andRespond(withSuccess(page(1, 10, 1, SONDA_JOB), MediaType.APPLICATION_JSON));

        client.fetchPage("java", remote, null, 1, 10);

        server.verify();
    }

    @Test
    void fetchPage_remoteNull_doesNotSendRemote() {
        server.expect(noQueryParam("remote"))
                .andRespond(withSuccess(page(1, 10, 1, SONDA_JOB), MediaType.APPLICATION_JSON));

        client.fetchPage("java", null, "ar", 1, 10);

        server.verify();
    }

    @Test
    void fetchPage_countryCodeWithText_sendsCountryCode() {
        server.expect(queryParam("country_code", "ar"))
                .andRespond(withSuccess(page(1, 10, 1, SONDA_JOB), MediaType.APPLICATION_JSON));

        client.fetchPage("java", null, "ar", 1, 10);

        server.verify();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "   ")
    void fetchPage_countryCodeNullOrBlank_doesNotSendCountryCode(String countryCode) {
        server.expect(noQueryParam("country_code"))
                .andRespond(withSuccess(page(1, 10, 1, SONDA_JOB), MediaType.APPLICATION_JSON));

        client.fetchPage("java", true, countryCode, 1, 10);

        server.verify();
    }

    // fetchPage: response mapping

    @Test
    void fetchPage_realisticResponse_mapsAllFields() {
        server.expect(path(SEARCH_JOBS_PATH))
                .andRespond(withSuccess(page(1, 20, 1, SONDA_JOB), MediaType.APPLICATION_JSON));

        GetOnBoardSearchResponse response = client.fetchPage("java", null, "ar", 1, 20);

        GetOnBoardJob.Attributes expectedAttributes = new GetOnBoardJob.Attributes(
                "Desarrollador Java",
                "<p>Título profesional de Ingeniería Civil Informática o equivalente.</p>",
                "<p>Amamos lo que hacemos y tenemos pasión por la innovación.</p>",
                "<p>Construir y mantener interfaces con React y servicios con Spring Boot.</p>",
                "<p>Flexibilidad laboral y beneficios corporativos.</p>",
                "<p>Experiencia con Docker / Kubernetes</p>",
                "hybrid",
                List.of("Chile"),
                1793993376L,
                toOne("Semi Senior"),
                new GetOnBoardJob.ToMany(List.of(named("Java"), named("React"), named("Spring Boot"))),
                toOne("SONDA"),
                null,
                null);
        GetOnBoardJob expectedJob = new GetOnBoardJob(SONDA_ID, expectedAttributes,
                new GetOnBoardJob.Links("https://www.getonbrd.com/jobs/desarrollador-java-sonda-santiago"));
        assertThat(response).isEqualTo(new GetOnBoardSearchResponse(
                List.of(expectedJob), new GetOnBoardSearchResponse.Meta(1, 20, 1)));
    }

    @Test
    void fetchPage_responseWithUnmappedFields_ignoresThem() {
        // Unmapped fields taken from the real response, at every nesting level.
        String job = """
                {
                  "id": "desarrollador-full-stack-java-ci-canada-remote",
                  "type": "job",
                  "attributes": {
                    "title": "Desarrollador Full-Stack Java",
                    "description_headline": "Requisitos indispensables",
                    "remote": true,
                    "remote_modality": "remote_local",
                    "remote_zone": null,
                    "countries": ["Remote"],
                    "lang": "lang_not_specified",
                    "category_name": "Programación",
                    "perks": ["remote_full"],
                    "min_salary": null,
                    "max_salary": null,
                    "published_at": 1793894544,
                    "response_time_in_days": {"min": null, "max": null},
                    "applications_count": 112,
                    "location_cities": {"data": []},
                    "modality": {"data": {"id": 2, "type": "modality"}},
                    "seniority": {"data": {"id": "3", "type": "seniority",
                      "attributes": {"name": "Semi Senior", "locale_key": "semi_senior"}}},
                    "tags": {"data": [{"id": "angular", "type": "tag",
                      "attributes": {"name": "Angular", "keywords": "AngularJS, Angular 2"}}]},
                    "company": {"data": {"id": "ci-canada", "type": "company",
                      "attributes": {"name": "CI Canadá", "country": "CO", "web": "https://cicanada.com"}}},
                    "location_tenants": {"data": [{"id": "chile", "type": "country",
                      "attributes": {"name": "Chile"}}]},
                    "location_regions": {"data": [{"id": "south_america", "type": "region",
                      "attributes": {"name": "South America"}}]}
                  },
                  "links": {"public_url": "https://www.getonbrd.com/jobs/desarrollador-full-stack-java-ci-canada-remote"}
                }
                """;
        String body = """
                {"data": [%s], "meta": {"page": 1, "per_page": 20, "total_pages": 1, "total": 1}}
                """.formatted(job);
        server.expect(path(SEARCH_JOBS_PATH)).andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

        GetOnBoardJob parsed = client.fetchPage("java", true, null, 1, 20).data().getFirst();

        assertThat(parsed.attributes().title()).isEqualTo("Desarrollador Full-Stack Java");
        assertThat(parsed.attributes().remoteModality()).isEqualTo("remote_local");
        assertThat(parsed.attributes().seniority()).isEqualTo(toOne("Semi Senior"));
        assertThat(parsed.attributes().tags().data()).containsExactly(named("Angular"));
        assertThat(parsed.attributes().company()).isEqualTo(toOne("CI Canadá"));
        assertThat(parsed.attributes().locationTenants().data()).containsExactly(named("Chile"));
        assertThat(parsed.attributes().locationRegions().data()).containsExactly(named("South America"));
    }

    @Test
    void fetchPage_relationshipsWithNullData_mapsNullData() {
        String job = """
                {
                  "id": "qa-junior-bc-tecnologia-santiago",
                  "type": "job",
                  "attributes": {
                    "title": "QA Junior",
                    "seniority": {"data": null},
                    "tags": {"data": null},
                    "company": {"data": null}
                  },
                  "links": {"public_url": "https://www.getonbrd.com/jobs/qa-junior-bc-tecnologia-santiago"}
                }
                """;
        server.expect(path(SEARCH_JOBS_PATH))
                .andRespond(withSuccess(page(1, 20, 1, job), MediaType.APPLICATION_JSON));

        GetOnBoardJob.Attributes attributes = client.fetchPage("java", null, "ar", 1, 20).data().getFirst().attributes();

        assertThat(attributes.title()).isEqualTo("QA Junior");
        assertThat(attributes.seniority().data()).isNull();
        assertThat(attributes.tags().data()).isNull();
        assertThat(attributes.company().data()).isNull();
    }

    // fetchPage: errors

    @Test
    void fetchPage_localizationConflict422_throwsGetOnBoardClientException() {
        server.expect(path(SEARCH_JOBS_PATH))
                .andRespond(withStatus(HttpStatus.UNPROCESSABLE_CONTENT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"message\": \"Localization conflict\"}"));

        assertThatThrownBy(() -> client.fetchPage("java", true, "ar", 1, 20))
                .isInstanceOf(GetOnBoardClientException.class)
                .hasMessageContaining("page 1");
    }

    @Test
    void fetchPage_serverError_throwsGetOnBoardClientException() {
        server.expect(path(SEARCH_JOBS_PATH)).andRespond(withServerError());

        assertThatThrownBy(() -> client.fetchPage("java", null, "ar", 1, 20))
                .isInstanceOf(GetOnBoardClientException.class);
    }

    @Test
    void fetchPage_emptyBody_throwsGetOnBoardClientException() {
        server.expect(path(SEARCH_JOBS_PATH)).andRespond(withSuccess());

        assertThatThrownBy(() -> client.fetchPage("java", null, "ar", 1, 20))
                .isInstanceOf(GetOnBoardClientException.class)
                .hasMessage("Get on Board returned an empty or incomplete body for page 1");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"meta\": {\"page\": 1, \"per_page\": 20, \"total_pages\": 1}}",
            "{\"data\": []}"
    })
    void fetchPage_bodyWithoutDataOrMeta_throwsGetOnBoardClientException(String body) {
        server.expect(path(SEARCH_JOBS_PATH)).andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.fetchPage("java", null, "ar", 1, 20))
                .isInstanceOf(GetOnBoardClientException.class)
                .hasMessage("Get on Board returned an empty or incomplete body for page 1");
    }

    @Test
    void fetchPage_truncatedJsonBody_throwsGetOnBoardClientExceptionWithRestClientCause() {
        String fullBody = page(1, 20, 1, SONDA_JOB);
        // Cut in the middle of the seniority name: "name": "Semi
        String truncatedBody = fullBody.substring(0, fullBody.indexOf("Semi Senior") + "Semi".length());
        server.expect(path(SEARCH_JOBS_PATH)).andRespond(withSuccess(truncatedBody, MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.fetchPage("java", null, "ar", 1, 20))
                .isInstanceOf(GetOnBoardClientException.class)
                .hasMessageContaining("page 1")
                .cause()
                .isExactlyInstanceOf(RestClientException.class)
                .hasCauseInstanceOf(HttpMessageNotReadableException.class);
    }

    // fetchPages

    @Test
    void fetchPages_threePages_accumulatesInOrderAndStopsAtTotalPages() {
        expectPage(1, 3, sondaLikeJob(SONDA_ID));
        expectPage(2, 3, sondaLikeJob(FORTY_TWO_LABS_ID));
        expectPage(3, 3, sondaLikeJob(FACTOR_IT_ID));

        List<GetOnBoardJob> jobs = client.fetchPages("java", null, "ar", 1, 5);

        assertThat(jobs).extracting(GetOnBoardJob::id).containsExactly(SONDA_ID, FORTY_TWO_LABS_ID, FACTOR_IT_ID);
        server.verify();
    }

    @Test
    void fetchPages_totalPagesAboveMaxPages_stopsAtMaxPages() {
        expectPage(1, 8, sondaLikeJob(SONDA_ID));
        expectPage(2, 8, sondaLikeJob(FORTY_TWO_LABS_ID));

        List<GetOnBoardJob> jobs = client.fetchPages("java", null, "ar", 1, 2);

        assertThat(jobs).extracting(GetOnBoardJob::id).containsExactly(SONDA_ID, FORTY_TWO_LABS_ID);
        server.verify();
    }

    @Test
    void fetchPages_singlePage_makesOneRequestWithoutWaiting() {
        Duration pageDelay = Duration.ofSeconds(5);
        GetOnBoardClient slowClient = clientWith(properties(pageDelay));
        expectPage(1, 1, SONDA_JOB);

        List<GetOnBoardJob> jobs = new ArrayList<>();
        Duration elapsed = elapsed(() -> jobs.addAll(slowClient.fetchPages("java", null, "ar", 20, 5)));

        assertThat(jobs).extracting(GetOnBoardJob::id).containsExactly(SONDA_ID);
        assertThat(elapsed).isLessThan(pageDelay);
        server.verify();
    }

    @Test
    void fetchPages_secondPageFails_throwsGetOnBoardClientException() {
        expectPage(1, 3, sondaLikeJob(SONDA_ID));
        server.expect(queryParam("page", "2")).andRespond(withServerError());

        assertThatThrownBy(() -> client.fetchPages("java", null, "ar", 1, 5))
                .isInstanceOf(GetOnBoardClientException.class)
                .hasMessageContaining("page 2");
        server.verify();
    }

    @Test
    void fetchPages_threePages_waitsPageDelayBetweenPages() {
        Duration pageDelay = Duration.ofMillis(300);
        GetOnBoardClient delayedClient = clientWith(properties(pageDelay));
        expectPage(1, 3, sondaLikeJob(SONDA_ID));
        expectPage(2, 3, sondaLikeJob(FORTY_TWO_LABS_ID));
        expectPage(3, 3, sondaLikeJob(FACTOR_IT_ID));

        Duration elapsed = elapsed(() -> delayedClient.fetchPages("java", null, "ar", 1, 5));

        assertThat(elapsed).isGreaterThanOrEqualTo(pageDelay.multipliedBy(2));
        server.verify();
    }

    @Test
    void fetchPages_interruptedWhileWaiting_throwsAndKeepsInterruptFlag() {
        expectPage(1, 2, sondaLikeJob(SONDA_ID));
        Thread.currentThread().interrupt();

        Throwable thrown = catchThrowable(() -> client.fetchPages("java", null, "ar", 1, 5));
        // Thread.interrupted() also clears the flag, so it does not leak into other tests.
        boolean stillInterrupted = Thread.interrupted();

        assertThat(thrown)
                .isInstanceOf(GetOnBoardClientException.class)
                .hasCauseInstanceOf(InterruptedException.class);
        assertThat(stillInterrupted).isTrue();
    }

    // fetchOffers

    @Test
    void fetchOffers_searchWithCountryCode_sendsSearchValuesAndConfiguredPerPageWithoutRemote() {
        server.expect(path(SEARCH_JOBS_PATH))
                .andExpect(request -> {
                    MultiValueMap<String, String> params = queryParams(request);
                    assertThat(params.get("query")).containsExactly("java");
                    assertThat(params.get("country_code")).containsExactly("ar");
                    assertThat(params.get("per_page")).containsExactly("20");
                    assertThat(params.get("page")).containsExactly("1");
                    assertThat(params).doesNotContainKey("remote");
                })
                .andRespond(withSuccess(page(1, 20, 1, SONDA_JOB), MediaType.APPLICATION_JSON));

        List<GetOnBoardJob> jobs = client.fetchOffers(List.of(new GetOnBoardSearch("java", null, "ar")));

        assertThat(jobs).extracting(GetOnBoardJob::id).containsExactly(SONDA_ID);
        server.verify();
    }

    @Test
    void fetchOffers_countryThenRemoteSearch_runsInOrderAndConcatenatesResults() {
        server.expect(queryParam("country_code", "ar"))
                .andExpect(noQueryParam("remote"))
                .andRespond(withSuccess(page(1, 20, 1, sondaLikeJob(SONDA_ID)), MediaType.APPLICATION_JSON));
        server.expect(queryParam("remote", "true"))
                .andExpect(noQueryParam("country_code"))
                .andRespond(withSuccess(page(1, 20, 1, sondaLikeJob(FACTOR_IT_ID)), MediaType.APPLICATION_JSON));

        List<GetOnBoardJob> jobs = client.fetchOffers(COUNTRY_THEN_REMOTE);

        assertThat(jobs).extracting(GetOnBoardJob::id).containsExactly(SONDA_ID, FACTOR_IT_ID);
        server.verify();
    }

    @Test
    void fetchOffers_twoSearchesOfTwoPages_requestsEachSearchPagesInOrder() {
        expectSearchPage(queryParam("country_code", "ar"), 1, 2, sondaLikeJob(SONDA_ID));
        expectSearchPage(queryParam("country_code", "ar"), 2, 2, sondaLikeJob(FORTY_TWO_LABS_ID));
        expectSearchPage(queryParam("remote", "true"), 1, 2, sondaLikeJob(FACTOR_IT_ID));
        expectSearchPage(queryParam("remote", "true"), 2, 2, sondaLikeJob(CI_CANADA_ID));

        List<GetOnBoardJob> jobs = client.fetchOffers(COUNTRY_THEN_REMOTE);

        assertThat(jobs).extracting(GetOnBoardJob::id)
                .containsExactly(SONDA_ID, FORTY_TWO_LABS_ID, FACTOR_IT_ID, CI_CANADA_ID);
        server.verify();
    }

    @Test
    void fetchOffers_sameJobInBothSearches_keepsFirstOccurrenceInOriginalOrder() {
        // The remote search returns the same SONDA offer again, with a different modality, to tell the copies apart.
        String sondaFromRemoteSearch = SONDA_JOB.replace("\"hybrid\"", "\"fully_remote\"");
        server.expect(queryParam("country_code", "ar")).andRespond(withSuccess(
                page(1, 20, 1, SONDA_JOB + "," + sondaLikeJob(FORTY_TWO_LABS_ID)), MediaType.APPLICATION_JSON));
        server.expect(queryParam("remote", "true")).andRespond(withSuccess(
                page(1, 20, 1, sondaLikeJob(FACTOR_IT_ID) + "," + sondaFromRemoteSearch), MediaType.APPLICATION_JSON));

        List<GetOnBoardJob> jobs = client.fetchOffers(COUNTRY_THEN_REMOTE);

        assertThat(jobs).extracting(GetOnBoardJob::id).containsExactly(SONDA_ID, FORTY_TWO_LABS_ID, FACTOR_IT_ID);
        assertThat(jobs.getFirst().attributes().remoteModality()).isEqualTo("hybrid");
    }

    @Test
    void fetchOffers_twoSearches_waitsPageDelayBetweenSearches() {
        Duration pageDelay = Duration.ofMillis(300);
        GetOnBoardClient delayedClient = clientWith(properties(pageDelay));
        server.expect(queryParam("country_code", "ar"))
                .andRespond(withSuccess(page(1, 20, 1, sondaLikeJob(SONDA_ID)), MediaType.APPLICATION_JSON));
        server.expect(queryParam("remote", "true"))
                .andRespond(withSuccess(page(1, 20, 1, sondaLikeJob(FACTOR_IT_ID)), MediaType.APPLICATION_JSON));

        Duration elapsed = elapsed(() -> delayedClient.fetchOffers(COUNTRY_THEN_REMOTE));

        assertThat(elapsed).isGreaterThanOrEqualTo(pageDelay);
        server.verify();
    }

    @Test
    void fetchOffers_singleSearch_doesNotWait() {
        Duration pageDelay = Duration.ofSeconds(5);
        GetOnBoardClient slowClient = clientWith(properties(pageDelay));
        server.expect(queryParam("remote", "true"))
                .andRespond(withSuccess(page(1, 20, 1, sondaLikeJob(FACTOR_IT_ID)), MediaType.APPLICATION_JSON));

        List<GetOnBoardJob> jobs = new ArrayList<>();
        Duration elapsed = elapsed(() -> jobs.addAll(slowClient.fetchOffers(List.of(new GetOnBoardSearch("java", true, null)))));

        assertThat(jobs).extracting(GetOnBoardJob::id).containsExactly(FACTOR_IT_ID);
        assertThat(elapsed).isLessThan(pageDelay);
        server.verify();
    }

    @Test
    void fetchOffers_secondSearchFails_throwsGetOnBoardClientException() {
        server.expect(queryParam("country_code", "ar"))
                .andRespond(withSuccess(page(1, 20, 1, sondaLikeJob(SONDA_ID)), MediaType.APPLICATION_JSON));
        server.expect(queryParam("remote", "true")).andRespond(withServerError());

        assertThatThrownBy(() -> client.fetchOffers(COUNTRY_THEN_REMOTE))
                .isInstanceOf(GetOnBoardClientException.class);
        server.verify();
    }

    private static Duration elapsed(Runnable call) {
        long start = System.nanoTime();
        call.run();
        return Duration.ofNanos(System.nanoTime() - start);
    }

    private GetOnBoardClient clientWith(GetOnBoardProperties properties) {
        return new GetOnBoardClient(restClientBuilder.build(), properties);
    }

    private void expectPage(int page, int totalPages, String job) {
        server.expect(queryParam("page", String.valueOf(page)))
                .andRespond(withSuccess(page(page, 1, totalPages, job), MediaType.APPLICATION_JSON));
    }

    private void expectSearchPage(RequestMatcher search, int page, int totalPages, String job) {
        server.expect(search)
                .andExpect(queryParam("page", String.valueOf(page)))
                .andRespond(withSuccess(page(page, 1, totalPages, job), MediaType.APPLICATION_JSON));
    }

    private static GetOnBoardProperties properties(Duration pageDelay) {
        return new GetOnBoardProperties(URI.create(BASE_URL), Duration.ofSeconds(5), Duration.ofSeconds(15),
                5, 20, pageDelay);
    }

    private static String page(int page, int perPage, int totalPages, String job) {
        return """
                {"data": [%s], "meta": {"page": %d, "per_page": %d, "total_pages": %d}}
                """.formatted(job, page, perPage, totalPages);
    }

    private static String sondaLikeJob(String id) {
        return SONDA_JOB.replace("\"id\": \"" + SONDA_ID + "\"", "\"id\": \"" + id + "\"");
    }

    private static GetOnBoardJob.ToOne toOne(String name) {
        return new GetOnBoardJob.ToOne(named(name));
    }

    private static GetOnBoardJob.NamedResource named(String name) {
        return new GetOnBoardJob.NamedResource(new GetOnBoardJob.NamedAttributes(name));
    }

    private static RequestMatcher path(String expectedPath) {
        return request -> assertThat(request.getURI().getPath()).isEqualTo(expectedPath);
    }

    private static RequestMatcher queryParam(String name, String expectedValue) {
        return request -> assertThat(queryParams(request).get(name)).containsExactly(expectedValue);
    }

    private static RequestMatcher noQueryParam(String name) {
        return request -> assertThat(queryParams(request)).doesNotContainKey(name);
    }

    // MockRestRequestMatchers.queryParam does not decode names, so "expand[]" would only match as "expand%5B%5D".
    private static MultiValueMap<String, String> queryParams(ClientHttpRequest request) {
        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        for (String pair : request.getURI().getRawQuery().split("&")) {
            String[] nameAndValue = pair.split("=", 2);
            params.add(decode(nameAndValue[0]), nameAndValue.length > 1 ? decode(nameAndValue[1]) : "");
        }
        return params;
    }

    private static String decode(String value) {
        return URLDecoder.decode(value, StandardCharsets.UTF_8);
    }
}
