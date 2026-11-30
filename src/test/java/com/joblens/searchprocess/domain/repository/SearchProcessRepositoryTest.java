package com.joblens.searchprocess.domain.repository;

import com.joblens.searchprocess.domain.entity.SearchProcess;
import com.joblens.searchprocess.domain.entity.SearchProcessStatus;
import com.joblens.support.JpaSliceTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static com.joblens.support.SqlFixtures.countWhere;
import static com.joblens.support.SqlFixtures.persistUser;
import static com.joblens.support.SqlFixtures.setCreatedAt;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.within;

@JpaSliceTest
class SearchProcessRepositoryTest {

    private static final String DESCRIPTION = "Java backend roles in Madrid";

    @Autowired
    private SearchProcessRepository searchProcessRepository;

    @Autowired
    private TestEntityManager entityManager;

    @Autowired
    private DataSource dataSource;

    // mapping

    @Test
    void save_newProcess_persistsAllColumns() {
        Long owner = persistUser(entityManager, "owner@example.com");
        SearchProcess saved = searchProcessRepository.saveAndFlush(new SearchProcess(owner, "Backend jobs", DESCRIPTION));
        entityManager.clear();

        SearchProcess found = searchProcessRepository.findById(saved.getId()).orElseThrow();

        assertThat(found.getPublicId()).isEqualTo(saved.getPublicId());
        assertThat(found.getName()).isEqualTo("Backend jobs");
        assertThat(found.getDescription()).isEqualTo(DESCRIPTION);
        assertThat(found.getStatus()).isEqualTo(SearchProcessStatus.ACTIVE);
        assertThat(found.getUserId()).isEqualTo(owner);
        assertThat(found.getCurrentConfigurationId()).isNull();
        assertThat(found.getCvId()).isNull();
        assertThat(found.getCreatedAt()).isCloseTo(saved.getCreatedAt(), within(1, ChronoUnit.MILLIS));
        assertThat(found.getUpdatedAt()).isCloseTo(saved.getUpdatedAt(), within(1, ChronoUnit.MILLIS));
    }

    // findByUserIdOrderByCreatedAtDesc

    @Test
    void findByUserIdOrderByCreatedAtDesc_processesOfSeveralUsers_returnsOnlyThatUsersProcessesNewestFirst() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long other = persistUser(entityManager, "other@example.com");
        SearchProcess middle = persistSearchProcess(owner, "Middle");
        SearchProcess newest = persistSearchProcess(owner, "Newest");
        SearchProcess oldest = persistSearchProcess(owner, "Oldest");
        SearchProcess othersNewest = persistSearchProcess(other, "Other");
        // Fixed timestamps, inserted out of order, so the result depends only on ORDER BY.
        setCreatedAt(entityManager, "search_process", middle.getId(), Instant.parse("2026-01-02T00:00:00Z"));
        setCreatedAt(entityManager, "search_process", newest.getId(), Instant.parse("2026-01-03T00:00:00Z"));
        setCreatedAt(entityManager, "search_process", oldest.getId(), Instant.parse("2026-01-01T00:00:00Z"));
        setCreatedAt(entityManager, "search_process", othersNewest.getId(), Instant.parse("2026-01-04T00:00:00Z"));
        entityManager.clear();

        assertThat(searchProcessRepository.findByUserIdOrderByCreatedAtDesc(owner))
                .extracting(SearchProcess::getName)
                .containsExactly("Newest", "Middle", "Oldest");
    }

    // findByPublicIdAndUserId

    @Test
    void findByPublicIdAndUserId_owner_returnsProcess() {
        Long owner = persistUser(entityManager, "owner@example.com");
        SearchProcess searchProcess = persistSearchProcess(owner, "Backend jobs");
        entityManager.clear();

        assertThat(searchProcessRepository.findByPublicIdAndUserId(searchProcess.getPublicId(), owner))
                .get()
                .extracting(SearchProcess::getId)
                .isEqualTo(searchProcess.getId());
    }

    @Test
    void findByPublicIdAndUserId_otherUsersProcess_returnsEmpty() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long other = persistUser(entityManager, "other@example.com");
        SearchProcess othersProcess = persistSearchProcess(other, "Backend jobs");

        assertThat(searchProcessRepository.findByPublicIdAndUserId(othersProcess.getPublicId(), owner)).isEmpty();
    }

    // findIdByPublicIdAndUserId

    @Test
    void findIdByPublicIdAndUserId_owner_returnsId() {
        Long owner = persistUser(entityManager, "owner@example.com");
        SearchProcess searchProcess = persistSearchProcess(owner, "Backend jobs");
        entityManager.clear();

        assertThat(searchProcessRepository.findIdByPublicIdAndUserId(searchProcess.getPublicId(), owner))
                .contains(searchProcess.getId());
    }

    @Test
    void findIdByPublicIdAndUserId_otherUsersProcess_returnsEmpty() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long other = persistUser(entityManager, "other@example.com");
        SearchProcess othersProcess = persistSearchProcess(other, "Backend jobs");

        assertThat(searchProcessRepository.findIdByPublicIdAndUserId(othersProcess.getPublicId(), owner)).isEmpty();
    }

    // findIdsByUserId

    @Test
    void findIdsByUserId_processesOfSeveralUsers_returnsOnlyThatUsersIds() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long other = persistUser(entityManager, "other@example.com");
        SearchProcess backend = persistSearchProcess(owner, "Backend jobs");
        SearchProcess frontend = persistSearchProcess(owner, "Frontend jobs");
        persistSearchProcess(other, "Data jobs");
        entityManager.clear();

        assertThat(searchProcessRepository.findIdsByUserId(owner))
                .containsExactlyInAnyOrder(backend.getId(), frontend.getId());
    }

    @Test
    void findIdsByUserId_userWithoutProcesses_returnsEmpty() {
        Long withoutProcesses = persistUser(entityManager, "owner@example.com");
        Long other = persistUser(entityManager, "other@example.com");
        persistSearchProcess(other, "Backend jobs");

        assertThat(searchProcessRepository.findIdsByUserId(withoutProcesses)).isEmpty();
    }

    // countByUserId

    @Test
    void countByUserId_activeAndPausedProcessesOfSeveralUsers_countsAllOfThatUsersProcesses() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long other = persistUser(entityManager, "other@example.com");
        persistSearchProcess(owner, "Backend jobs");
        SearchProcess paused = persistSearchProcess(owner, "Frontend jobs");
        paused.pause();
        entityManager.flush();
        persistSearchProcess(other, "Data jobs");

        assertThat(searchProcessRepository.countByUserId(owner)).isEqualTo(2);
    }

    // lockByUserId

    // The test transaction holds the lock; another connection probes it without waiting.
    @Test
    void lockByUserId_lockHeld_otherTransactionCannotLockSameUser() throws SQLException {
        searchProcessRepository.lockByUserId(1L);

        assertThat(tryLockFromAnotherConnection(1L)).isFalse();
    }

    @Test
    void lockByUserId_lockHeld_otherTransactionCanLockOtherUser() throws SQLException {
        searchProcessRepository.lockByUserId(1L);

        assertThat(tryLockFromAnotherConnection(2L)).isTrue();
    }

    // findIdsByStatusOrderById

    @Test
    void findIdsByStatusOrderById_activeAndPausedProcessesOfSeveralUsers_returnsOnlyActiveIdsAscending() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long other = persistUser(entityManager, "other@example.com");
        SearchProcess backend = persistSearchProcess(owner, "Backend jobs");
        SearchProcess paused = persistSearchProcess(owner, "Frontend jobs");
        paused.pause();
        SearchProcess othersProcess = persistSearchProcess(other, "Data jobs");
        entityManager.flush();
        entityManager.clear();

        assertThat(searchProcessRepository.findIdsByStatusOrderById(SearchProcessStatus.ACTIVE))
                .containsExactly(backend.getId(), othersProcess.getId());
    }

    // clearCurrentConfigurationByUserId

    @Test
    void clearCurrentConfigurationByUserId_processesOfSeveralUsers_clearsOnlyThatUsersProcesses() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long other = persistUser(entityManager, "other@example.com");
        SearchProcess backend = persistSearchProcess(owner, "Backend jobs");
        SearchProcess frontend = persistSearchProcess(owner, "Frontend jobs");
        SearchProcess othersProcess = persistSearchProcess(other, "Data jobs");
        setCurrentConfiguration(backend, persistConfiguration(backend));
        setCurrentConfiguration(frontend, persistConfiguration(frontend));
        Long othersConfiguration = persistConfiguration(othersProcess);
        setCurrentConfiguration(othersProcess, othersConfiguration);

        searchProcessRepository.clearCurrentConfigurationByUserId(owner);
        entityManager.clear();

        assertThat(searchProcessRepository.findById(backend.getId()).orElseThrow().getCurrentConfigurationId())
                .isNull();
        assertThat(searchProcessRepository.findById(frontend.getId()).orElseThrow().getCurrentConfigurationId())
                .isNull();
        assertThat(searchProcessRepository.findById(othersProcess.getId()).orElseThrow().getCurrentConfigurationId())
                .isEqualTo(othersConfiguration);
    }

    // deleteAllByUserId

    @Test
    void deleteAllByUserId_processesOfSeveralUsers_deletesOnlyThatUsersProcesses() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long other = persistUser(entityManager, "other@example.com");
        persistSearchProcess(owner, "Backend jobs");
        persistSearchProcess(owner, "Frontend jobs");
        persistSearchProcess(other, "Data jobs");

        searchProcessRepository.deleteAllByUserId(owner);

        assertThat(countSearchProcessesInDatabase(owner)).isZero();
        assertThat(countSearchProcessesInDatabase(other)).isEqualTo(1);
    }

    @Test
    void deleteAllByUserId_userWithoutProcesses_changesNothing() {
        Long withoutProcesses = persistUser(entityManager, "owner@example.com");
        Long other = persistUser(entityManager, "other@example.com");
        persistSearchProcess(other, "Backend jobs");

        assertThatCode(() -> searchProcessRepository.deleteAllByUserId(withoutProcesses)).doesNotThrowAnyException();

        assertThat(countSearchProcessesInDatabase(other)).isEqualTo(1);
    }

    private SearchProcess persistSearchProcess(Long userId, String name) {
        return entityManager.persistAndFlush(new SearchProcess(userId, name, DESCRIPTION));
    }

    // Inserted with SQL so this module's tests don't depend on the configuration module's Configuration entity.
    private Long persistConfiguration(SearchProcess searchProcess) {
        Number id = (Number) entityManager.getEntityManager()
                .createNativeQuery("""
                        insert into configuration (public_id, name, job_position, search_process_id, created_at)
                        values (:publicId, 'Backend search', 'Java developer', :searchProcessId, now())
                        returning id""")
                .setParameter("publicId", UUID.randomUUID())
                .setParameter("searchProcessId", searchProcess.getId())
                .getSingleResult();
        return id.longValue();
    }

    private void setCurrentConfiguration(SearchProcess searchProcess, Long configurationId) {
        entityManager.getEntityManager()
                .createNativeQuery("update search_process set current_configuration_id = :configurationId where id = :id")
                .setParameter("configurationId", configurationId)
                .setParameter("id", searchProcess.getId())
                .executeUpdate();
    }

    // Runs in autocommit, so a lock it gets is released when the statement ends.
    private boolean tryLockFromAnotherConnection(Long userId) throws SQLException {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement("select pg_try_advisory_xact_lock(?)")) {
            statement.setLong(1, userId);
            try (ResultSet result = statement.executeQuery()) {
                result.next();
                return result.getBoolean(1);
            }
        }
    }

    private long countSearchProcessesInDatabase(Long userId) {
        return countWhere(entityManager, "search_process", "user_account_id", userId);
    }
}
