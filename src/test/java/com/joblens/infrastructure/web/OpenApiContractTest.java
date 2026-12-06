package com.joblens.infrastructure.web;

import com.atlassian.oai.validator.OpenApiInteractionValidator;
import com.atlassian.oai.validator.mockmvc.MockMvcRequest;
import com.atlassian.oai.validator.mockmvc.MockMvcResponse;
import com.atlassian.oai.validator.model.Request;
import com.atlassian.oai.validator.report.ValidationReport;
import com.atlassian.oai.validator.whitelist.ValidationErrorsWhitelist;
import com.jayway.jsonpath.JsonPath;
import com.joblens.analysis.domain.analyzing.OfferAnalyzer;
import com.joblens.analysis.domain.entity.AnalysisResult;
import com.joblens.analysis.infrastructure.AnalysisLimitProperties;
import com.joblens.infrastructure.llm.LlmClientException;
import com.joblens.offer.domain.scoring.OfferScore;
import com.joblens.offer.domain.scoring.OfferScorer;
import com.joblens.offer.infrastructure.EvaluationLimitProperties;
import com.joblens.support.DatabaseCleaner;
import com.joblens.support.FlowIntegrationTest;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.parser.OpenAPIV3Parser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.ResultMatcher;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static com.atlassian.oai.validator.mockmvc.OpenApiValidationMatchers.openApi;
import static com.atlassian.oai.validator.whitelist.rule.WhitelistRules.allOf;
import static com.atlassian.oai.validator.whitelist.rule.WhitelistRules.isRequest;
import static com.atlassian.oai.validator.whitelist.rule.WhitelistRules.messageHasKey;
import static com.atlassian.oai.validator.whitelist.rule.WhitelistRules.methodIs;
import static com.atlassian.oai.validator.whitelist.rule.WhitelistRules.pathContainsRegexp;
import static com.joblens.support.AuthFlowRequests.bearer;
import static com.joblens.support.PdfTestFiles.pdf;
import static com.joblens.support.SqlFixtures.persistEvaluation;
import static com.joblens.support.SqlFixtures.persistOffer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.springframework.http.HttpMethod.DELETE;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpMethod.PUT;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Contract test: every operation of src/main/resources/openapi/openapi.yaml is called on the real application, and
 * every request and response is validated against the spec (documented status, headers, content type and JSON
 * schema). Not @Transactional, like the other flow tests. Ingestion is disabled in the test profile, so offers and
 * their first evaluation are inserted with SQL. Both LLM ports are mocked so no test calls Groq; that gives this
 * class its own context.
 */
@FlowIntegrationTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class OpenApiContractTest {

    private static final String SPEC = "openapi/openapi.yaml";
    // The spec's server is http://localhost:8080/api/v1: its paths are relative to this base path.
    private static final String BASE_PATH = "/api/v1";
    private static final OpenApiInteractionValidator VALIDATOR = OpenApiInteractionValidator
            .createForSpecificationUrl(SPEC)
            .withBasePathOverride(BASE_PATH)
            // Merges allOf branches, so the injected additionalProperties: false of one branch doesn't reject the
            // properties of the other (OfferSummaryResponse and OfferDetailResponse extend OfferBase).
            .withResolveCombinators(true)
            // MockMvc keeps multipart parts out of the raw request body, which is all the validator reads.
            .withWhitelist(ValidationErrorsWhitelist.create().withRule("MockMvc multipart body",
                    allOf(isRequest(), methodIs(PathItem.HttpMethod.POST), pathContainsRegexp("/cvs$"),
                            messageHasKey("validation.request.body.missing"))))
            .build();
    // "METHOD /path" of every operation called by this class, compared with the spec by the coverage guard.
    private static final Set<String> EXERCISED_OPERATIONS = ConcurrentHashMap.newKeySet();

    private static final String EMAIL = "contract@example.com";
    private static final String PASSWORD = "S3cure-Passw0rd";
    private static final String NEW_PASSWORD = "N3w-S3cure-Passw0rd";
    private static final String UNKNOWN_ID = "6f1d2c3b-4a5e-4f60-8b7c-9d0e1f2a3b4c";
    private static final String MALFORMED_ID = "not-a-uuid";
    private static final OfferScore SCORE = new OfferScore(72, "Pide Java y Spring Boot, pero es híbrida.");
    private static final AnalysisResult ANALYSIS = new AnalysisResult("Encaja con tu experiencia en Java.",
            "Destaca tus proyectos con Spring Boot.", "Experiencia con Java.", "No muestra Docker.",
            "Añade tus proyectos con Docker.");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private DatabaseCleaner databaseCleaner;

    @Autowired
    private EvaluationLimitProperties evaluationLimitProperties;

    @Autowired
    private AnalysisLimitProperties analysisLimitProperties;

    @MockitoBean
    private OfferScorer offerScorer;

    @MockitoBean
    private OfferAnalyzer offerAnalyzer;

    @BeforeEach
    @AfterEach
    void cleanDatabase() {
        databaseCleaner.clean();
    }

    // In the order of Appendix E of docs/API_DOCUMENTATION.md, with the operations it leaves out in between.
    @Test
    void everyOperation_validFlow_requestsAndResponsesMatchSpec() throws Exception {
        call(jsonRequest(POST, "/auth/register").content(credentials(EMAIL, PASSWORD)), 201);
        MvcResult login = call(jsonRequest(POST, "/auth/login").content(credentials(EMAIL, PASSWORD)), 200)
                .andReturn();
        String token = bearer(login);
        call(authenticated(GET, token, "/users/me"), 200);

        String cvId = uploadCv(token);
        call(authenticated(GET, token, "/cvs"), 200);
        call(authenticated(GET, token, "/cvs/{publicId}", cvId).accept(MediaType.APPLICATION_PDF), 200)
                .andExpect(content().contentType(MediaType.APPLICATION_PDF));

        String searchProcessId = createSearchProcess(token, "Backend jobs");
        call(authenticated(GET, token, "/search-processes"), 200);
        call(authenticated(GET, token, "/search-processes/{publicId}", searchProcessId), 200);
        call(authenticatedJson(PUT, token, "/search-processes/{publicId}", searchProcessId)
                .content("""
                        {"name": "Java backend jobs", "description": "Java backend roles in Madrid or remote"}
                        """), 200);

        String configurationId = createConfiguration(token, searchProcessId, "Java backend in Madrid");
        call(authenticated(GET, token, "/search-processes/{searchProcessPublicId}/configurations",
                searchProcessId), 200);
        call(authenticated(GET, token,
                "/search-processes/{searchProcessPublicId}/configurations/{configurationPublicId}",
                searchProcessId, configurationId), 200);
        setCurrentConfiguration(token, searchProcessId, configurationId);
        assignCv(token, searchProcessId, cvId);
        call(authenticated(POST, token, "/search-processes/{publicId}/pause", searchProcessId), 200);
        call(authenticated(POST, token, "/search-processes/{publicId}/resume", searchProcessId), 200);

        String offerId = insertEvaluatedOffer(searchProcessId, configurationId);
        call(authenticated(GET, token, "/search-processes/{searchProcessPublicId}/offers", searchProcessId)
                .param("favourite", "false")
                .param("sort", "score,desc")
                .param("page", "0")
                .param("size", "20"), 200)
                .andExpect(jsonPath("$.content[0].publicId").value(offerId));
        call(authenticated(GET, token, "/search-processes/{searchProcessPublicId}/offers/{offerPublicId}",
                searchProcessId, offerId), 200);
        // A manual evaluation needs a current configuration that has not evaluated the offer yet.
        setCurrentConfiguration(token, searchProcessId,
                createConfiguration(token, searchProcessId, "Remote Java backend"));
        given(offerScorer.score(any(), any())).willReturn(SCORE);
        evaluate(token, searchProcessId, offerId, 201);
        call(authenticated(PUT, token, "/search-processes/{searchProcessPublicId}/offers/{offerPublicId}/favourite",
                searchProcessId, offerId), 204);
        call(authenticated(DELETE, token,
                "/search-processes/{searchProcessPublicId}/offers/{offerPublicId}/favourite",
                searchProcessId, offerId), 204);
        given(offerAnalyzer.analyze(any(), any(), any())).willReturn(ANALYSIS);
        analyze(token, searchProcessId, offerId, 201);
        call(authenticated(GET, token, "/search-processes/{searchProcessPublicId}/offers/{offerPublicId}/analyses",
                searchProcessId, offerId), 200);

        MvcResult refreshed = call(jsonRequest(POST, "/auth/refresh")
                .content(refreshTokenBody(JsonPath.read(login.getResponse().getContentAsString(),
                        "$.refreshToken"))), 200).andReturn();
        call(authenticatedJson(PUT, token, "/users/me/password")
                .content(passwordChange(PASSWORD, NEW_PASSWORD)), 204);
        call(jsonRequest(POST, "/auth/logout").content(refreshTokenBody(JsonPath.read(
                refreshed.getResponse().getContentAsString(), "$.refreshToken"))), 204);
        call(authenticated(DELETE, token, "/search-processes/{publicId}", searchProcessId), 204);
        call(authenticatedJson(DELETE, token, "/users/me").content(passwordBody(NEW_PASSWORD)), 204);
    }

    // The validator checks security only when an operation declares it, and this spec declares it once at the top
    // level, so it accepts this request without a token. The 401 response is still validated.
    @Test
    void protectedEndpoint_withoutAccessToken_returns401AccessTokenInvalidMatchingSpec() throws Exception {
        callError(request(GET, "/search-processes"), 401, "ACCESS_TOKEN_INVALID");
    }

    // The client asks for the PDF, but errors are always JSON, as the spec documents them.
    @Test
    void getCvFile_acceptPdfWithUnknownOrMalformedId_returnsJsonErrorsMatchingSpec() throws Exception {
        String token = registerAndLogIn();

        call(authenticated(GET, token, "/cvs/{publicId}", UNKNOWN_ID).accept(MediaType.APPLICATION_PDF), 404)
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.code").value("CV_NOT_FOUND"));
        callWithInvalidRequest(authenticated(GET, token, "/cvs/{publicId}", MALFORMED_ID)
                        .accept(MediaType.APPLICATION_PDF), 400, "INVALID_REQUEST_PARAMETER",
                "validation.request.parameter.schema.format.uuid")
                .andExpect(content().contentType(MediaType.APPLICATION_JSON));
    }

    @Test
    void authenticationAndUserOperations_documentedErrors_matchSpec() throws Exception {
        String token = registerAndLogIn();

        callError(jsonRequest(POST, "/auth/register").content(credentials(EMAIL, PASSWORD)), 409,
                "EMAIL_ALREADY_EXISTS");
        callWithInvalidRequest(jsonRequest(POST, "/auth/register").content(credentials("not-an-email", PASSWORD)),
                400, "VALIDATION_ERROR", "validation.request.body.schema.format.email");
        callError(jsonRequest(POST, "/auth/login").content(credentials(EMAIL, "Wrong-Passw0rd")), 401,
                "INVALID_CREDENTIALS");
        callError(jsonRequest(POST, "/auth/refresh").content(refreshTokenBody("unknown-refresh-token")), 401,
                "REFRESH_TOKEN_INVALID");
        callError(jsonRequest(POST, "/auth/logout").content(refreshTokenBody(" ")), 400, "VALIDATION_ERROR");
        callError(authenticated(GET, "Bearer not-a-jwt", "/users/me"), 401, "ACCESS_TOKEN_INVALID");
        callError(authenticatedJson(PUT, token, "/users/me/password").content(passwordChange(PASSWORD, PASSWORD)),
                400, "NEW_PASSWORD_SAME_AS_CURRENT");
        callError(authenticatedJson(DELETE, token, "/users/me").content(passwordBody("Wrong-Passw0rd")), 400,
                "INVALID_CURRENT_PASSWORD");
    }

    @Test
    void cvOperations_documentedErrors_matchSpec() throws Exception {
        String token = registerAndLogIn();

        callError(authenticatedMultipart(token).file(cvFile("not-a-pdf.pdf", "plain text".getBytes())), 400,
                "CV_FILE_INVALID_FORMAT");
        callError(authenticated(GET, "Bearer not-a-jwt", "/cvs"), 401, "ACCESS_TOKEN_INVALID");
    }

    @Test
    void searchProcessAndConfigurationOperations_documentedErrors_matchSpec() throws Exception {
        String token = registerAndLogIn();

        callError(authenticatedJson(POST, token, "/search-processes").content("""
                {"name": " "}
                """), 400, "VALIDATION_ERROR");
        callError(authenticated(GET, "Bearer not-a-jwt", "/search-processes"), 401, "ACCESS_TOKEN_INVALID");
        callError(authenticated(GET, token, "/search-processes/{publicId}", UNKNOWN_ID), 404,
                "SEARCH_PROCESS_NOT_FOUND");
        callError(authenticatedJson(PUT, token, "/search-processes/{publicId}", UNKNOWN_ID).content("""
                {"name": "Java backend jobs"}
                """), 404, "SEARCH_PROCESS_NOT_FOUND");
        callError(authenticated(DELETE, token, "/search-processes/{publicId}", UNKNOWN_ID), 404,
                "SEARCH_PROCESS_NOT_FOUND");
        callError(authenticated(POST, token, "/search-processes/{publicId}/pause", UNKNOWN_ID), 404,
                "SEARCH_PROCESS_NOT_FOUND");
        callWithInvalidRequest(authenticated(POST, token, "/search-processes/{publicId}/resume", MALFORMED_ID), 400,
                "INVALID_REQUEST_PARAMETER", "validation.request.parameter.schema.format.uuid");
        callError(authenticated(GET, token, "/search-processes/{searchProcessPublicId}/configurations", UNKNOWN_ID),
                404, "SEARCH_PROCESS_NOT_FOUND");

        String searchProcessId = createSearchProcess(token, "Backend jobs");
        callError(authenticated(PUT, token, "/search-processes/{publicId}/cv/{cvPublicId}", searchProcessId,
                UNKNOWN_ID), 404, "CV_NOT_FOUND");
        callError(authenticated(PUT, token, "/search-processes/{publicId}/configuration/{configurationPublicId}",
                searchProcessId, UNKNOWN_ID), 404, "CONFIGURATION_NOT_FOUND");
        callError(authenticatedJson(POST, token, "/search-processes/{searchProcessPublicId}/configurations",
                searchProcessId).content("""
                {"name": "Java backend in Madrid", "jobPosition": " "}
                """), 400, "VALIDATION_ERROR");
        callError(authenticated(GET, token,
                "/search-processes/{searchProcessPublicId}/configurations/{configurationPublicId}",
                searchProcessId, UNKNOWN_ID), 404, "CONFIGURATION_NOT_FOUND");
    }

    @Test
    void offerOperations_documentedErrors_matchSpec() throws Exception {
        String token = registerAndLogIn();
        String searchProcessId = createSearchProcess(token, "Backend jobs");
        String configurationId = createConfiguration(token, searchProcessId, "Java backend in Madrid");
        setCurrentConfiguration(token, searchProcessId, configurationId);
        String offerId = insertEvaluatedOffer(searchProcessId, configurationId);

        callWithInvalidRequest(authenticated(GET, token, "/search-processes/{searchProcessPublicId}/offers",
                        searchProcessId).param("size", "101"), 400, "INVALID_REQUEST_PARAMETER",
                "validation.request.parameter.schema.maximum");
        callError(authenticated(GET, token, "/search-processes/{searchProcessPublicId}/offers/{offerPublicId}",
                searchProcessId, UNKNOWN_ID), 404, "OFFER_NOT_FOUND");
        callError(authenticated(PUT, token,
                "/search-processes/{searchProcessPublicId}/offers/{offerPublicId}/favourite",
                searchProcessId, UNKNOWN_ID), 404, "OFFER_NOT_FOUND");
        callError(authenticated(DELETE, token,
                "/search-processes/{searchProcessPublicId}/offers/{offerPublicId}/favourite",
                UNKNOWN_ID, offerId), 404, "SEARCH_PROCESS_NOT_FOUND");
        expectErrorCode(evaluate(token, searchProcessId, offerId, 409), "EVALUATION_ALREADY_EXISTS");

        setCurrentConfiguration(token, searchProcessId,
                createConfiguration(token, searchProcessId, "Remote Java backend"));
        given(offerScorer.score(any(), any())).willThrow(new LlmClientException("Groq is down"));
        // Failed calls count towards the daily limit, so the limit is reached without saving an evaluation.
        for (int i = 0; i < evaluationLimitProperties.maxPerUserPerDay(); i++) {
            expectErrorCode(evaluate(token, searchProcessId, offerId, 503), "EVALUATION_UNAVAILABLE");
        }
        expectErrorCode(evaluate(token, searchProcessId, offerId, 429), "EVALUATION_LIMIT_EXCEEDED");
    }

    @Test
    void analysisOperations_documentedErrors_matchSpec() throws Exception {
        String token = registerAndLogIn();
        String searchProcessId = createSearchProcess(token, "Backend jobs");
        String configurationId = createConfiguration(token, searchProcessId, "Java backend in Madrid");
        setCurrentConfiguration(token, searchProcessId, configurationId);
        String offerId = insertEvaluatedOffer(searchProcessId, configurationId);

        callError(authenticated(GET, token,
                "/search-processes/{searchProcessPublicId}/offers/{offerPublicId}/analyses",
                searchProcessId, UNKNOWN_ID), 404, "OFFER_NOT_FOUND");
        expectErrorCode(analyze(token, searchProcessId, offerId, 409), "SEARCH_PROCESS_WITHOUT_CV");

        assignCv(token, searchProcessId, uploadCv(token));
        given(offerAnalyzer.analyze(any(), any(), any())).willReturn(ANALYSIS);
        analyze(token, searchProcessId, offerId, 201);
        expectErrorCode(analyze(token, searchProcessId, offerId, 409), "ANALYSIS_ALREADY_EXISTS");

        setCurrentConfiguration(token, searchProcessId,
                createConfiguration(token, searchProcessId, "Remote Java backend"));
        given(offerAnalyzer.analyze(any(), any(), any())).willThrow(new LlmClientException("Groq is down"));
        // The successful analysis above counts too, and so do failed calls.
        for (int i = 1; i < analysisLimitProperties.maxPerUserPerDay(); i++) {
            expectErrorCode(analyze(token, searchProcessId, offerId, 503), "ANALYSIS_UNAVAILABLE");
        }
        expectErrorCode(analyze(token, searchProcessId, offerId, 429), "ANALYSIS_LIMIT_EXCEEDED");
    }

    // Runs last: it needs the operations recorded by the other tests of this class.
    @Test
    @Order(Integer.MAX_VALUE)
    void spec_everyOperation_isExercisedByContractTest() {
        Set<String> specOperations = new TreeSet<>();
        new OpenAPIV3Parser().read(SPEC).getPaths().forEach((path, item) ->
                item.readOperationsMap().keySet().forEach(method -> specOperations.add(method + " " + path)));

        assertThat(new TreeSet<>(EXERCISED_OPERATIONS)).isEqualTo(specOperations);
    }

    private String registerAndLogIn() throws Exception {
        call(jsonRequest(POST, "/auth/register").content(credentials(EMAIL, PASSWORD)), 201);
        return bearer(call(jsonRequest(POST, "/auth/login").content(credentials(EMAIL, PASSWORD)), 200)
                .andReturn());
    }

    private String uploadCv(String token) throws Exception {
        return publicIdFrom(call(authenticatedMultipart(token)
                .file(cvFile("john-doe-cv.pdf", pdf("John Doe, Java developer"))), 201));
    }

    private String createSearchProcess(String token, String name) throws Exception {
        return publicIdFrom(call(authenticatedJson(POST, token, "/search-processes").content("""
                {"name": "%s", "description": "Java backend roles in Madrid"}
                """.formatted(name)), 201));
    }

    private String createConfiguration(String token, String searchProcessId, String name) throws Exception {
        return publicIdFrom(call(authenticatedJson(POST, token,
                "/search-processes/{searchProcessPublicId}/configurations", searchProcessId).content("""
                {"name": "%s", "description": "Mid-level backend roles with Java",
                 "jobPosition": "Backend developer", "excludedKeywords": "PHP, .NET",
                 "technologies": "Java, Spring Boot, PostgreSQL", "experience": "3 years",
                 "location": "Madrid, Spain", "workMode": "HYBRID"}
                """.formatted(name)), 201));
    }

    private void setCurrentConfiguration(String token, String searchProcessId, String configurationId)
            throws Exception {
        call(authenticated(PUT, token, "/search-processes/{publicId}/configuration/{configurationPublicId}",
                searchProcessId, configurationId), 200);
    }

    private void assignCv(String token, String searchProcessId, String cvId) throws Exception {
        call(authenticated(PUT, token, "/search-processes/{publicId}/cv/{cvPublicId}", searchProcessId, cvId), 200);
    }

    private ResultActions evaluate(String token, String searchProcessId, String offerId, int expectedStatus)
            throws Exception {
        return call(authenticated(POST, token,
                "/search-processes/{searchProcessPublicId}/offers/{offerPublicId}/evaluations",
                searchProcessId, offerId), expectedStatus);
    }

    private ResultActions analyze(String token, String searchProcessId, String offerId, int expectedStatus)
            throws Exception {
        return call(authenticated(POST, token,
                "/search-processes/{searchProcessPublicId}/offers/{offerPublicId}/analyses",
                searchProcessId, offerId), expectedStatus);
    }

    // Inserted with SQL because ingestion is disabled in the test profile.
    private String insertEvaluatedOffer(String searchProcessId, String configurationId) {
        Long offerId = persistOffer(jdbcTemplate);
        persistEvaluation(jdbcTemplate, idByPublicId("search_process", searchProcessId), offerId,
                idByPublicId("configuration", configurationId), 80, Instant.now());
        return jdbcTemplate.queryForObject("select public_id from offer where id = ?", UUID.class, offerId)
                .toString();
    }

    private Long idByPublicId(String table, String publicId) {
        return jdbcTemplate.queryForObject("select id from " + table + " where public_id = ?::uuid", Long.class,
                publicId);
    }

    // A request that follows the spec: the request and the response are both validated.
    private ResultActions call(RequestBuilder request, int expectedStatus) throws Exception {
        return mockMvc.perform(request)
                .andExpect(status().is(expectedStatus))
                .andExpect(openApi().isValid(VALIDATOR));
    }

    private ResultActions callError(RequestBuilder request, int expectedStatus, String code)
            throws Exception {
        return expectErrorCode(call(request, expectedStatus), code);
    }

    // A request that breaks the spec on purpose: it must break only the given rule, and the response must still
    // match the spec.
    private ResultActions callWithInvalidRequest(RequestBuilder request, int expectedStatus,
                                                 String code, String brokenRequestRule) throws Exception {
        return expectErrorCode(mockMvc.perform(request)
                .andExpect(status().is(expectedStatus))
                .andExpect(requestBreaksOnly(brokenRequestRule))
                .andExpect(responseMatchesSpec()), code);
    }

    private static ResultActions expectErrorCode(ResultActions result, String code) throws Exception {
        return result.andExpect(jsonPath("$.code").value(code));
    }

    private static ResultMatcher requestBreaksOnly(String rule) {
        return result -> assertThat(errorKeys(VALIDATOR.validateRequest(MockMvcRequest.of(result.getRequest()))))
                .isNotEmpty()
                .containsOnly(rule);
    }

    private static ResultMatcher responseMatchesSpec() {
        return result -> assertThat(errorKeys(VALIDATOR.validateResponse(result.getRequest().getRequestURI(),
                Request.Method.valueOf(result.getRequest().getMethod()),
                MockMvcResponse.of(result.getResponse())))).isEmpty();
    }

    // Only ERROR messages fail a validation, as in the library's own isValid matcher.
    private static List<String> errorKeys(ValidationReport report) {
        return report.getMessages().stream()
                .filter(message -> message.getLevel() == ValidationReport.Level.ERROR)
                .map(ValidationReport.Message::getKey)
                .toList();
    }

    private static MockHttpServletRequestBuilder request(HttpMethod method, String path, Object... uriVariables) {
        EXERCISED_OPERATIONS.add(method.name().toUpperCase() + " " + path);
        return MockMvcRequestBuilders.request(method, BASE_PATH + path, uriVariables);
    }

    private static MockHttpServletRequestBuilder jsonRequest(HttpMethod method, String path) {
        return request(method, path).contentType(MediaType.APPLICATION_JSON);
    }

    private static MockHttpServletRequestBuilder authenticated(HttpMethod method, String bearer, String path,
                                                               Object... uriVariables) {
        return request(method, path, uriVariables).header(HttpHeaders.AUTHORIZATION, bearer);
    }

    private static MockHttpServletRequestBuilder authenticatedJson(HttpMethod method, String bearer, String path,
                                                                   Object... uriVariables) {
        return authenticated(method, bearer, path, uriVariables).contentType(MediaType.APPLICATION_JSON);
    }

    private static MockMultipartHttpServletRequestBuilder authenticatedMultipart(String bearer) {
        EXERCISED_OPERATIONS.add("POST /cvs");
        MockMultipartHttpServletRequestBuilder request = MockMvcRequestBuilders.multipart(BASE_PATH + "/cvs");
        request.header(HttpHeaders.AUTHORIZATION, bearer);
        return request;
    }

    private static MockMultipartFile cvFile(String fileName, byte[] content) {
        return new MockMultipartFile("file", fileName, MediaType.APPLICATION_PDF_VALUE, content);
    }

    private static String publicIdFrom(ResultActions result) throws Exception {
        return JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.publicId");
    }

    private static String credentials(String email, String password) {
        return """
                {"email": "%s", "password": "%s"}
                """.formatted(email, password);
    }

    private static String refreshTokenBody(String refreshToken) {
        return """
                {"refreshToken": "%s"}
                """.formatted(refreshToken);
    }

    private static String passwordChange(String currentPassword, String newPassword) {
        return """
                {"currentPassword": "%s", "newPassword": "%s"}
                """.formatted(currentPassword, newPassword);
    }

    private static String passwordBody(String password) {
        return """
                {"password": "%s"}
                """.formatted(password);
    }
}
