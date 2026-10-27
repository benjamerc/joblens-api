package com.joblens.searchprocess;

import com.joblens.authentication.api.AuthenticatedUser;
import com.joblens.searchprocess.domain.entity.SearchProcessStatus;
import com.joblens.searchprocess.domain.service.SearchProcessService;
import com.joblens.searchprocess.web.dto.response.SearchProcessResponse;
import com.joblens.support.PostgresTestcontainersConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Not @Transactional on purpose: every service call commits, so the status and the
 * updatedAt generated at flush are read back from the database as they were persisted.
 */
@SpringBootTest
@Import(PostgresTestcontainersConfig.class)
@ActiveProfiles("test")
class SearchProcessFlowIntegrationTest {

    private static final String NAME = "Backend jobs";
    private static final String DESCRIPTION = "Java backend roles in Madrid";

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private SearchProcessService searchProcessService;

    // Also after each test, so leftover search_process rows don't break userRepository.deleteAll() in the other flow tests.
    @BeforeEach
    @AfterEach
    void cleanDatabase() {
        jdbcTemplate.update("delete from search_process");
        jdbcTemplate.update("delete from refresh_token");
        jdbcTemplate.update("delete from user_account");
    }

    @Test
    void update_ownProcess_persistsNameAndDescriptionAndReturnsStoredUpdatedAt() {
        AuthenticatedUser owner = insertUser("owner@example.com");
        UUID publicId = searchProcessService.create(owner, NAME, DESCRIPTION).publicId();
        Instant originalUpdatedAt = storedUpdatedAt(publicId);

        SearchProcessResponse response = searchProcessService.update(owner, publicId,
                "Frontend jobs", "React roles in Barcelona");

        assertThat(response.name()).isEqualTo("Frontend jobs");
        assertThat(response.description()).isEqualTo("React roles in Barcelona");
        assertThat(response.updatedAt()).isAfter(originalUpdatedAt);
        assertThat(storedName(publicId)).isEqualTo("Frontend jobs");
        assertThat(storedDescription(publicId)).isEqualTo("React roles in Barcelona");
        assertThat(response.updatedAt()).isEqualTo(storedUpdatedAt(publicId));
    }

    @Test
    void pause_activeProcess_persistsPausedStatusAndReturnsStoredUpdatedAt() {
        AuthenticatedUser owner = insertUser("owner@example.com");
        UUID publicId = searchProcessService.create(owner, NAME, DESCRIPTION).publicId();
        Instant originalUpdatedAt = storedUpdatedAt(publicId);

        SearchProcessResponse response = searchProcessService.pause(owner, publicId);

        assertThat(response.status()).isEqualTo(SearchProcessStatus.PAUSED);
        assertThat(response.updatedAt()).isAfter(originalUpdatedAt);
        assertThat(storedStatus(publicId)).isEqualTo("PAUSED");
        assertThat(response.updatedAt()).isEqualTo(storedUpdatedAt(publicId));
    }

    @Test
    void pause_alreadyPausedProcess_keepsStatusAndUpdatedAt() {
        AuthenticatedUser owner = insertUser("owner@example.com");
        UUID publicId = searchProcessService.create(owner, NAME, DESCRIPTION).publicId();
        searchProcessService.pause(owner, publicId);
        Instant pausedUpdatedAt = storedUpdatedAt(publicId);

        SearchProcessResponse response = searchProcessService.pause(owner, publicId);

        assertThat(response.status()).isEqualTo(SearchProcessStatus.PAUSED);
        assertThat(response.updatedAt()).isEqualTo(pausedUpdatedAt);
        assertThat(storedStatus(publicId)).isEqualTo("PAUSED");
        assertThat(storedUpdatedAt(publicId)).isEqualTo(pausedUpdatedAt);
    }

    @Test
    void delete_ownProcess_removesRow() {
        AuthenticatedUser owner = insertUser("owner@example.com");
        UUID publicId = searchProcessService.create(owner, NAME, DESCRIPTION).publicId();

        searchProcessService.delete(owner, publicId);

        assertThat(processExists(publicId)).isFalse();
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

    private boolean processExists(UUID publicId) {
        return jdbcTemplate.queryForObject(
                "select exists(select 1 from search_process where public_id = ?)", Boolean.class, publicId);
    }

    private Instant storedUpdatedAt(UUID publicId) {
        return jdbcTemplate.queryForObject(
                "select updated_at from search_process where public_id = ?", OffsetDateTime.class, publicId)
                .toInstant();
    }
}
