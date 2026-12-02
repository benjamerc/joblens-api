package com.joblens.searchprocess;

import com.jayway.jsonpath.JsonPath;
import com.joblens.authentication.api.AuthenticatedUser;
import com.joblens.searchprocess.api.SearchProcessActivated;
import com.joblens.searchprocess.api.SearchProcessApi;
import com.joblens.searchprocess.domain.entity.SearchProcessStatus;
import com.joblens.searchprocess.domain.service.SearchProcessService;
import com.joblens.searchprocess.infrastructure.SearchProcessProperties;
import com.joblens.searchprocess.web.dto.response.SearchProcessResponse;
import com.joblens.support.DatabaseCleaner;
import com.joblens.support.FlowIntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

import static com.joblens.support.ApiErrorAssertions.expectError;
import static com.joblens.support.AuthFlowRequests.bearer;
import static com.joblens.support.AuthFlowRequests.deleteAccount;
import static com.joblens.support.AuthFlowRequests.registerAndLogin;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Not @Transactional on purpose: every service call commits, so the status and the
 * updatedAt generated at flush are read back from the database as they were persisted.
 * Events are recorded so the ingestion trigger can be checked without the listener, which the
 * test profile disables.
 */
@FlowIntegrationTest
@RecordApplicationEvents
class SearchProcessFlowIntegrationTest {

    private static final String NAME = "Backend jobs";
    private static final String DESCRIPTION = "Java backend roles in Madrid";
    private static final String EMAIL = "search-process-flow@example.com";
    private static final String PASSWORD = "secret-password";
    private static final Instant BACKDATED_UPDATED_AT = Instant.parse("2020-01-01T00:00:00Z");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private SearchProcessService searchProcessService;

    @Autowired
    private SearchProcessApi searchProcessApi;

    @Autowired
    private SearchProcessProperties searchProcessProperties;

    @Autowired
    private ApplicationEvents applicationEvents;

    @Autowired
    private DatabaseCleaner databaseCleaner;

    @BeforeEach
    @AfterEach
    void cleanDatabase() {
        databaseCleaner.clean();
    }

    @Test
    void update_ownProcess_persistsNameAndDescriptionAndReturnsStoredUpdatedAt() {
        AuthenticatedUser owner = insertUser("owner@example.com");
        UUID publicId = searchProcessService.create(owner, NAME, DESCRIPTION).publicId();
        backdateUpdatedAt(publicId);

        SearchProcessResponse response = searchProcessService.update(owner, publicId,
                "Frontend jobs", "React roles in Barcelona");

        assertThat(response.name()).isEqualTo("Frontend jobs");
        assertThat(response.description()).isEqualTo("React roles in Barcelona");
        assertThat(response.updatedAt()).isAfterOrEqualTo(response.createdAt());
        assertThat(storedName(publicId)).isEqualTo("Frontend jobs");
        assertThat(storedDescription(publicId)).isEqualTo("React roles in Barcelona");
        assertThat(response.updatedAt()).isEqualTo(storedUpdatedAt(publicId));
    }

    @Test
    void pause_activeProcess_persistsPausedStatusAndReturnsStoredUpdatedAt() {
        AuthenticatedUser owner = insertUser("owner@example.com");
        UUID publicId = searchProcessService.create(owner, NAME, DESCRIPTION).publicId();
        backdateUpdatedAt(publicId);

        SearchProcessResponse response = searchProcessService.pause(owner, publicId);

        assertThat(response.status()).isEqualTo(SearchProcessStatus.PAUSED);
        assertThat(response.updatedAt()).isAfterOrEqualTo(response.createdAt());
        assertThat(storedStatus(publicId)).isEqualTo("PAUSED");
        assertThat(response.updatedAt()).isEqualTo(storedUpdatedAt(publicId));
    }

    @Test
    void pause_alreadyPausedProcess_keepsStatusAndUpdatedAt() {
        AuthenticatedUser owner = insertUser("owner@example.com");
        UUID publicId = searchProcessService.create(owner, NAME, DESCRIPTION).publicId();
        searchProcessService.pause(owner, publicId);
        backdateUpdatedAt(publicId);

        SearchProcessResponse response = searchProcessService.pause(owner, publicId);

        assertThat(response.status()).isEqualTo(SearchProcessStatus.PAUSED);
        assertThat(response.updatedAt()).isEqualTo(BACKDATED_UPDATED_AT);
        assertThat(storedStatus(publicId)).isEqualTo("PAUSED");
        assertThat(storedUpdatedAt(publicId)).isEqualTo(BACKDATED_UPDATED_AT);
    }

    @Test
    void delete_ownProcess_removesRow() {
        AuthenticatedUser owner = insertUser("owner@example.com");
        UUID publicId = searchProcessService.create(owner, NAME, DESCRIPTION).publicId();

        searchProcessService.delete(owner, publicId);

        assertThat(processExists(publicId)).isFalse();
    }

    @Test
    void delete_processWithCurrentConfiguration_removesProcessAndItsConfigurations() {
        AuthenticatedUser owner = insertUser("owner@example.com");
        UUID publicId = searchProcessService.create(owner, NAME, DESCRIPTION).publicId();
        UUID otherProcess = searchProcessService.create(owner, "Frontend jobs", null).publicId();
        insertConfiguration(publicId);
        linkCurrentConfiguration(publicId, insertConfiguration(publicId));
        UUID otherProcessConfiguration = insertConfiguration(otherProcess);

        searchProcessService.delete(owner, publicId);

        assertThat(processExists(publicId)).isFalse();
        assertThat(processExists(otherProcess)).isTrue();
        assertThat(jdbcTemplate.queryForList("select public_id from configuration", UUID.class))
                .containsExactly(otherProcessConfiguration);
    }

    @Test
    void get_otherUsersProcess_returns404SearchProcessNotFound() throws Exception {
        UUID publicId = searchProcessService.create(insertUser("owner@example.com"), NAME, DESCRIPTION).publicId();
        String otherToken = bearer(registerAndLogin(mockMvc, EMAIL, PASSWORD));
        String path = "/search-processes/" + publicId;

        expectError(mockMvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, otherToken)), 404,
                "SEARCH_PROCESS_NOT_FOUND", "Search process not found", path);
    }

    @Test
    void update_otherUsersProcess_returns404AndKeepsStoredName() throws Exception {
        UUID publicId = searchProcessService.create(insertUser("owner@example.com"), NAME, DESCRIPTION).publicId();
        String otherToken = bearer(registerAndLogin(mockMvc, EMAIL, PASSWORD));
        String path = "/search-processes/" + publicId;

        expectError(mockMvc.perform(put(path)
                        .header(HttpHeaders.AUTHORIZATION, otherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Frontend jobs"}
                                """)), 404,
                "SEARCH_PROCESS_NOT_FOUND", "Search process not found", path);

        assertThat(storedName(publicId)).isEqualTo(NAME);
    }

    @Test
    void delete_otherUsersProcess_returns404AndKeepsRow() throws Exception {
        UUID publicId = searchProcessService.create(insertUser("owner@example.com"), NAME, DESCRIPTION).publicId();
        String otherToken = bearer(registerAndLogin(mockMvc, EMAIL, PASSWORD));
        String path = "/search-processes/" + publicId;

        expectError(mockMvc.perform(delete(path).header(HttpHeaders.AUTHORIZATION, otherToken)), 404,
                "SEARCH_PROCESS_NOT_FOUND", "Search process not found", path);

        assertThat(processExists(publicId)).isTrue();
    }

    @Test
    void assignCv_otherUsersCv_returns404CvNotFoundAndKeepsProcessWithoutCv() throws Exception {
        String token = bearer(registerAndLogin(mockMvc, EMAIL, PASSWORD));
        UUID publicId = searchProcessService.create(userByEmail(EMAIL), NAME, DESCRIPTION).publicId();
        UUID otherUsersCv = jdbcTemplate.queryForObject("select public_id from cv where id = ?", UUID.class,
                insertCv(insertUser("other@example.com").id()));
        String path = "/search-processes/" + publicId + "/cv/" + otherUsersCv;

        expectError(mockMvc.perform(put(path).header(HttpHeaders.AUTHORIZATION, token)), 404,
                "CV_NOT_FOUND", "CV not found", path);

        assertThat(storedCvId(publicId)).isNull();
    }

    @Test
    void assignConfiguration_otherProcessConfiguration_returns404AndKeepsProcessWithoutConfiguration()
            throws Exception {
        String token = bearer(registerAndLogin(mockMvc, EMAIL, PASSWORD));
        AuthenticatedUser owner = userByEmail(EMAIL);
        UUID publicId = searchProcessService.create(owner, NAME, DESCRIPTION).publicId();
        UUID otherProcess = searchProcessService.create(owner, "Frontend jobs", null).publicId();
        String path = "/search-processes/" + publicId + "/configuration/" + insertConfiguration(otherProcess);

        expectError(mockMvc.perform(put(path).header(HttpHeaders.AUTHORIZATION, token)), 404,
                "CONFIGURATION_NOT_FOUND", "Configuration not found", path);

        assertThat(storedCurrentConfigurationId(publicId)).isNull();
    }

    @Test
    void deleteAccount_userWithSearchProcessesAndCv_deletesUserProcessesAndCv() throws Exception {
        String token = bearer(registerAndLogin(mockMvc, EMAIL, PASSWORD));
        AuthenticatedUser owner = userByEmail(EMAIL);
        UUID withCv = searchProcessService.create(owner, NAME, DESCRIPTION).publicId();
        searchProcessService.create(owner, "Frontend jobs", null);
        linkCv(withCv, insertCv(owner.id()));
        AuthenticatedUser other = insertUser("other@example.com");
        UUID otherProcess = searchProcessService.create(other, NAME, null).publicId();
        linkCurrentConfiguration(otherProcess, insertConfiguration(otherProcess));
        Long otherCurrentConfiguration = storedCurrentConfigurationId(otherProcess);
        insertCv(other.id());

        deleteAccount(mockMvc, token, PASSWORD).andExpect(status().isNoContent());

        assertThat(jdbcTemplate.queryForList("select id from user_account", Long.class)).containsExactly(other.id());
        assertThat(jdbcTemplate.queryForList("select public_id from search_process", UUID.class))
                .containsExactly(otherProcess);
        assertThat(jdbcTemplate.queryForList("select user_account_id from cv", Long.class)).containsExactly(other.id());
        assertThat(storedCurrentConfigurationId(otherProcess)).isEqualTo(otherCurrentConfiguration);
    }

    @Test
    void deleteAccount_userWithCurrentConfigurationAndCv_deletesAllRows() throws Exception {
        String token = bearer(registerAndLogin(mockMvc, EMAIL, PASSWORD));
        AuthenticatedUser owner = userByEmail(EMAIL);
        UUID publicId = searchProcessService.create(owner, NAME, DESCRIPTION).publicId();
        linkCv(publicId, insertCv(owner.id()));
        insertConfiguration(publicId);
        linkCurrentConfiguration(publicId, insertConfiguration(publicId));

        deleteAccount(mockMvc, token, PASSWORD).andExpect(status().isNoContent());

        assertThat(countRows("user_account")).isZero();
        assertThat(countRows("search_process")).isZero();
        assertThat(countRows("configuration")).isZero();
        assertThat(countRows("cv")).isZero();
    }

    @Test
    void createAndList_viaHttp_persistsProcessOwnedByUserAndListsOnlyOwnProcesses() throws Exception {
        String token = bearer(registerAndLogin(mockMvc, EMAIL, PASSWORD));
        searchProcessService.create(insertUser("other@example.com"), "Frontend jobs", null);

        UUID publicId = createProcess(token, "  " + NAME + "  ");

        assertThat(storedName(publicId)).isEqualTo(NAME);
        assertThat(storedStatus(publicId)).isEqualTo("ACTIVE");
        assertThat(jdbcTemplate.queryForObject(
                "select user_account_id from search_process where public_id = ?", Long.class, publicId))
                .isEqualTo(userByEmail(EMAIL).id());
        mockMvc.perform(get("/search-processes").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].publicId").value(publicId.toString()));
    }

    @Test
    void create_userAtProcessLimit_returns409SearchProcessLimitReachedAndStoresNothing() throws Exception {
        String token = bearer(registerAndLogin(mockMvc, EMAIL, PASSWORD));
        for (int i = 0; i < searchProcessProperties.maxPerUser(); i++) {
            createProcess(token, NAME);
        }

        expectError(postProcess(token, NAME), 409, "SEARCH_PROCESS_LIMIT_REACHED",
                "You have reached the maximum number of search processes allowed", "/search-processes");

        assertThat(countRows("search_process")).isEqualTo(searchProcessProperties.maxPerUser());
    }

    @Test
    void assignCvAndConfiguration_ownResources_persistsBothAndReturnsThemFromGet() throws Exception {
        String token = bearer(registerAndLogin(mockMvc, EMAIL, PASSWORD));
        UUID publicId = createProcess(token, NAME);
        Long cvId = insertCv(userByEmail(EMAIL).id());
        UUID cvPublicId = jdbcTemplate.queryForObject("select public_id from cv where id = ?", UUID.class, cvId);
        UUID configurationPublicId = insertConfiguration(publicId);

        mockMvc.perform(put("/search-processes/{publicId}/cv/{cvPublicId}", publicId, cvPublicId)
                        .header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cvPublicId").value(cvPublicId.toString()));
        mockMvc.perform(put("/search-processes/{publicId}/configuration/{configurationPublicId}",
                        publicId, configurationPublicId)
                        .header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentConfigurationPublicId").value(configurationPublicId.toString()))
                .andExpect(jsonPath("$.cvPublicId").value(cvPublicId.toString()));

        assertThat(storedCvId(publicId)).isEqualTo(cvId);
        mockMvc.perform(get("/search-processes/{publicId}", publicId).header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentConfigurationPublicId").value(configurationPublicId.toString()))
                .andExpect(jsonPath("$.cvPublicId").value(cvPublicId.toString()));
    }

    @Test
    void assignConfiguration_firstThenAnother_publishesSearchProcessActivatedOnlyForTheFirst() throws Exception {
        String token = bearer(registerAndLogin(mockMvc, EMAIL, PASSWORD));
        UUID publicId = createProcess(token, NAME);
        UUID first = insertConfiguration(publicId);
        UUID second = insertConfiguration(publicId);

        putConfiguration(token, publicId, first).andExpect(status().isOk());
        putConfiguration(token, publicId, second).andExpect(status().isOk());

        assertThat(applicationEvents.stream(SearchProcessActivated.class))
                .containsExactly(new SearchProcessActivated(processId(publicId), userByEmail(EMAIL).id()));
    }

    @Test
    void pause_activeProcessWithConfiguration_leavesItOutOfTheProcessesToIngest() throws Exception {
        String token = bearer(registerAndLogin(mockMvc, EMAIL, PASSWORD));
        UUID paused = createProcess(token, NAME);
        UUID active = createProcess(token, "Frontend jobs");
        linkCurrentConfiguration(paused, insertConfiguration(paused));

        mockMvc.perform(post("/search-processes/{publicId}/pause", paused).header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAUSED"));

        assertThat(searchProcessApi.findActiveProcessIds()).containsExactly(processId(active));
        assertThat(searchProcessApi.findCurrentStateById(processId(paused)))
                .hasValueSatisfying(state -> assertThat(state.active()).isFalse());
    }

    @Test
    void resume_pausedProcess_persistsActiveStatusAndAddsItBackToTheProcessesToIngest() throws Exception {
        String token = bearer(registerAndLogin(mockMvc, EMAIL, PASSWORD));
        UUID publicId = createProcess(token, NAME);
        linkCurrentConfiguration(publicId, insertConfiguration(publicId));
        Long configurationId = storedCurrentConfigurationId(publicId);
        mockMvc.perform(post("/search-processes/{publicId}/pause", publicId).header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk());

        mockMvc.perform(post("/search-processes/{publicId}/resume", publicId).header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        assertThat(storedStatus(publicId)).isEqualTo("ACTIVE");
        assertThat(searchProcessApi.findActiveProcessIds()).containsExactly(processId(publicId));
        assertThat(searchProcessApi.findCurrentStateById(processId(publicId)))
                .hasValueSatisfying(state -> {
                    assertThat(state.active()).isTrue();
                    assertThat(state.currentConfigurationId()).isEqualTo(configurationId);
                });
    }

    @Test
    void delete_processWithEvaluatedAndFavouriteOffer_removesItsRowsAndKeepsSharedOfferAndOtherProcesses()
            throws Exception {
        String token = bearer(registerAndLogin(mockMvc, EMAIL, PASSWORD));
        UUID deleted = createProcess(token, NAME);
        UUID sibling = createProcess(token, "Frontend jobs");
        UUID foreign = searchProcessService.create(insertUser("other@example.com"), NAME, null).publicId();
        Long offerId = insertOffer();
        insertEvaluationAndFavourite(deleted, offerId);
        insertEvaluationAndFavourite(sibling, offerId);
        insertEvaluationAndFavourite(foreign, offerId);

        mockMvc.perform(delete("/search-processes/{publicId}", deleted).header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isNoContent());

        assertThat(jdbcTemplate.queryForList("select search_process_id from search_process_offer", Long.class))
                .containsExactlyInAnyOrder(processId(sibling), processId(foreign));
        assertThat(jdbcTemplate.queryForList("select search_process_id from favourite_offer", Long.class))
                .containsExactlyInAnyOrder(processId(sibling), processId(foreign));
        assertThat(jdbcTemplate.queryForList("select id from offer", Long.class)).containsExactly(offerId);
    }

    @Test
    void deleteAccount_userWithEvaluatedFavouriteAndAnalysedOffer_deletesItsRowsAndKeepsOtherUsersAndSharedOffer()
            throws Exception {
        String token = bearer(registerAndLogin(mockMvc, EMAIL, PASSWORD));
        UUID publicId = createProcess(token, NAME);
        Long cvId = insertCv(userByEmail(EMAIL).id());
        linkCv(publicId, cvId);
        UUID foreign = searchProcessService.create(insertUser("other@example.com"), NAME, null).publicId();
        Long offerId = insertOffer();
        Long configurationId = insertEvaluationAndFavourite(publicId, offerId);
        insertEvaluationAndFavourite(foreign, offerId);
        insertAnalysis(processId(publicId), offerId, configurationId, cvId);
        Long foreignId = processId(foreign);

        deleteAccount(mockMvc, token, PASSWORD).andExpect(status().isNoContent());

        assertThat(jdbcTemplate.queryForList("select public_id from search_process", UUID.class))
                .containsExactly(foreign);
        assertThat(jdbcTemplate.queryForList("select search_process_id from search_process_offer", Long.class))
                .containsExactly(foreignId);
        assertThat(jdbcTemplate.queryForList("select search_process_id from favourite_offer", Long.class))
                .containsExactly(foreignId);
        assertThat(countRows("analysis")).isZero();
        assertThat(jdbcTemplate.queryForList("select id from offer", Long.class)).containsExactly(offerId);
    }

    private UUID createProcess(String token, String name) throws Exception {
        String publicId = JsonPath.read(postProcess(token, name)
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.publicId");
        return UUID.fromString(publicId);
    }

    private ResultActions postProcess(String token, String name) throws Exception {
        return mockMvc.perform(post("/search-processes")
                .header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"name": "%s"}
                        """.formatted(name)));
    }

    private ResultActions putConfiguration(String token, UUID publicId, UUID configurationPublicId)
            throws Exception {
        return mockMvc.perform(put("/search-processes/{publicId}/configuration/{configurationPublicId}",
                publicId, configurationPublicId)
                .header(HttpHeaders.AUTHORIZATION, token));
    }

    private Long processId(UUID publicId) {
        return jdbcTemplate.queryForObject("select id from search_process where public_id = ?", Long.class, publicId);
    }

    // Inserted with SQL so this module's tests don't depend on the offer module's internals.
    private Long insertOffer() {
        return jdbcTemplate.queryForObject("""
                insert into offer (public_id, title, description, url, technologies, work_mode, job_platform,
                                   advertiser, publication_date, created_at)
                values (?, 'Backend developer', 'Java and Spring', ?, 'Java, Spring', 'REMOTE', 'GET_ON_BOARD',
                        'Acme', now(), now())
                returning id""", Long.class, UUID.randomUUID(), "https://example.com/jobs/" + UUID.randomUUID());
    }

    // An evaluation under a new configuration of the process, plus a favourite. Returns the configuration id.
    private Long insertEvaluationAndFavourite(UUID searchProcessPublicId, Long offerId) {
        Long searchProcessId = processId(searchProcessPublicId);
        Long configurationId = jdbcTemplate.queryForObject("select id from configuration where public_id = ?",
                Long.class, insertConfiguration(searchProcessPublicId));
        jdbcTemplate.update("""
                insert into search_process_offer (search_process_id, offer_id, configuration_id, score,
                                                  justification, created_at)
                values (?, ?, ?, 80, 'Buen encaje', now())""", searchProcessId, offerId, configurationId);
        jdbcTemplate.update("""
                insert into favourite_offer (search_process_id, offer_id, created_at)
                values (?, ?, now())""", searchProcessId, offerId);
        return configurationId;
    }

    // Inserted with SQL so this module's tests don't depend on the analysis module's internals.
    private void insertAnalysis(Long searchProcessId, Long offerId, Long configurationId, Long cvId) {
        jdbcTemplate.update("""
                insert into analysis (search_process_id, offer_id, configuration_id, cv_id, result, created_at)
                values (?, ?, ?, ?, '{}'::jsonb, now())""", searchProcessId, offerId, configurationId, cvId);
    }

    private AuthenticatedUser userByEmail(String email) {
        return jdbcTemplate.queryForObject(
                "select id, public_id from user_account where email = ?",
                (rs, rowNum) -> new AuthenticatedUser(rs.getLong("id"), rs.getObject("public_id", UUID.class)), email);
    }

    // Inserted with SQL so this module's tests don't depend on the configuration module's internals.
    private UUID insertConfiguration(UUID searchProcessPublicId) {
        UUID publicId = UUID.randomUUID();
        jdbcTemplate.update("""
                insert into configuration (public_id, name, job_position, search_process_id, created_at)
                values (?, 'Java roles', 'Backend developer',
                        (select id from search_process where public_id = ?), now())""",
                publicId, searchProcessPublicId);
        return publicId;
    }

    private void linkCurrentConfiguration(UUID searchProcessPublicId, UUID configurationPublicId) {
        jdbcTemplate.update("""
                update search_process
                set current_configuration_id = (select id from configuration where public_id = ?)
                where public_id = ?""", configurationPublicId, searchProcessPublicId);
    }

    // Inserted with SQL so this module's tests don't depend on the cv module's internals.
    private Long insertCv(Long userId) {
        return jdbcTemplate.queryForObject("""
                insert into cv (public_id, file_name, content, storage_key, user_account_id, created_at)
                values (?, 'cv.pdf', 'Jane Doe', ?, ?, now())
                returning id""", Long.class, UUID.randomUUID(), UUID.randomUUID().toString(), userId);
    }

    private void linkCv(UUID searchProcessPublicId, Long cvId) {
        jdbcTemplate.update("update search_process set cv_id = ? where public_id = ?", cvId, searchProcessPublicId);
    }

    private long countRows(String table) {
        return jdbcTemplate.queryForObject("select count(*) from " + table, Long.class);
    }

    // Inserted with SQL so this module's tests don't depend on the authentication module's User entity.
    private AuthenticatedUser insertUser(String email) {
        UUID publicId = UUID.randomUUID();
        Long id = jdbcTemplate.queryForObject("""
                insert into user_account (public_id, email, password_hash, created_at, updated_at)
                values (?, ?, 'hashed-password', now(), now())
                returning id""", Long.class, publicId, email);
        return new AuthenticatedUser(id, publicId);
    }

    private String storedName(UUID publicId) {
        return jdbcTemplate.queryForObject(
                "select name from search_process where public_id = ?", String.class, publicId);
    }

    private String storedDescription(UUID publicId) {
        return jdbcTemplate.queryForObject(
                "select description from search_process where public_id = ?", String.class, publicId);
    }

    private String storedStatus(UUID publicId) {
        return jdbcTemplate.queryForObject(
                "select status from search_process where public_id = ?", String.class, publicId);
    }

    private Long storedCvId(UUID publicId) {
        return jdbcTemplate.queryForObject(
                "select cv_id from search_process where public_id = ?", Long.class, publicId);
    }

    private Long storedCurrentConfigurationId(UUID publicId) {
        return jdbcTemplate.queryForObject(
                "select current_configuration_id from search_process where public_id = ?", Long.class, publicId);
    }

    private boolean processExists(UUID publicId) {
        return jdbcTemplate.queryForObject(
                "select exists(select 1 from search_process where public_id = ?)", Boolean.class, publicId);
    }

    // Far in the past, so the assertions don't depend on how far the real clock moved between two calls.
    private void backdateUpdatedAt(UUID publicId) {
        jdbcTemplate.update("update search_process set updated_at = ? where public_id = ?",
                BACKDATED_UPDATED_AT.atOffset(ZoneOffset.UTC), publicId);
    }

    private Instant storedUpdatedAt(UUID publicId) {
        return jdbcTemplate.queryForObject(
                "select updated_at from search_process where public_id = ?", OffsetDateTime.class, publicId)
                .toInstant();
    }
}
