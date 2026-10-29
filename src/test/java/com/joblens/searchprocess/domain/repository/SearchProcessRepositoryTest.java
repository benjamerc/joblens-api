package com.joblens.searchprocess.domain.repository;

import com.joblens.searchprocess.domain.entity.SearchProcess;
import com.joblens.searchprocess.domain.entity.SearchProcessStatus;
import com.joblens.support.PostgresTestcontainersConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.within;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(PostgresTestcontainersConfig.class)
@ActiveProfiles("test")
class SearchProcessRepositoryTest {

    private static final String DESCRIPTION = "Java backend roles in Madrid";

    @Autowired
    private SearchProcessRepository searchProcessRepository;

    @Autowired
    private TestEntityManager entityManager;

    // mapping

    @Test
    void save_newProcess_persistsAllColumns() {
        Long owner = persistUser("owner@example.com");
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
        Long owner = persistUser("owner@example.com");
        Long other = persistUser("other@example.com");
        SearchProcess middle = persistSearchProcess(owner, "Middle");
        SearchProcess newest = persistSearchProcess(owner, "Newest");
        SearchProcess oldest = persistSearchProcess(owner, "Oldest");
        SearchProcess othersNewest = persistSearchProcess(other, "Other");
        // Fixed timestamps, inserted out of order, so the result depends only on ORDER BY.
        setCreatedAt(middle, Instant.parse("2026-01-02T00:00:00Z"));
        setCreatedAt(newest, Instant.parse("2026-01-03T00:00:00Z"));
        setCreatedAt(oldest, Instant.parse("2026-01-01T00:00:00Z"));
        setCreatedAt(othersNewest, Instant.parse("2026-01-04T00:00:00Z"));
        entityManager.clear();

        assertThat(searchProcessRepository.findByUserIdOrderByCreatedAtDesc(owner))
                .extracting(SearchProcess::getName)
                .containsExactly("Newest", "Middle", "Oldest");
    }

    // findByPublicIdAndUserId

    @Test
    void findByPublicIdAndUserId_owner_returnsProcess() {
        Long owner = persistUser("owner@example.com");
        SearchProcess searchProcess = persistSearchProcess(owner, "Backend jobs");
        entityManager.clear();

        assertThat(searchProcessRepository.findByPublicIdAndUserId(searchProcess.getPublicId(), owner))
                .get()
                .extracting(SearchProcess::getId)
                .isEqualTo(searchProcess.getId());
    }

    @Test
    void findByPublicIdAndUserId_otherUsersProcess_returnsEmpty() {
        Long owner = persistUser("owner@example.com");
        Long other = persistUser("other@example.com");
        SearchProcess othersProcess = persistSearchProcess(other, "Backend jobs");

        assertThat(searchProcessRepository.findByPublicIdAndUserId(othersProcess.getPublicId(), owner)).isEmpty();
    }

    // findIdByPublicIdAndUserId

    @Test
    void findIdByPublicIdAndUserId_owner_returnsId() {
        Long owner = persistUser("owner@example.com");
        SearchProcess searchProcess = persistSearchProcess(owner, "Backend jobs");
        entityManager.clear();

        assertThat(searchProcessRepository.findIdByPublicIdAndUserId(searchProcess.getPublicId(), owner))
                .contains(searchProcess.getId());
    }

    @Test
    void findIdByPublicIdAndUserId_otherUsersProcess_returnsEmpty() {
        Long owner = persistUser("owner@example.com");
        Long other = persistUser("other@example.com");
        SearchProcess othersProcess = persistSearchProcess(other, "Backend jobs");

        assertThat(searchProcessRepository.findIdByPublicIdAndUserId(othersProcess.getPublicId(), owner)).isEmpty();
    }

    // findIdsByUserId

    @Test
    void findIdsByUserId_processesOfSeveralUsers_returnsOnlyThatUsersIds() {
        Long owner = persistUser("owner@example.com");
        Long other = persistUser("other@example.com");
        SearchProcess backend = persistSearchProcess(owner, "Backend jobs");
        SearchProcess frontend = persistSearchProcess(owner, "Frontend jobs");
        persistSearchProcess(other, "Data jobs");
        entityManager.clear();

        assertThat(searchProcessRepository.findIdsByUserId(owner))
                .containsExactlyInAnyOrder(backend.getId(), frontend.getId());
    }

    @Test
    void findIdsByUserId_userWithoutProcesses_returnsEmpty() {
        Long withoutProcesses = persistUser("owner@example.com");
        Long other = persistUser("other@example.com");
        persistSearchProcess(other, "Backend jobs");

        assertThat(searchProcessRepository.findIdsByUserId(withoutProcesses)).isEmpty();
    }

    // clearCurrentConfigurationByUserId

    @Test
    void clearCurrentConfigurationByUserId_processesOfSeveralUsers_clearsOnlyThatUsersProcesses() {
        Long owner = persistUser("owner@example.com");
        Long other = persistUser("other@example.com");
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
        Long owner = persistUser("owner@example.com");
        Long other = persistUser("other@example.com");
        persistSearchProcess(owner, "Backend jobs");
        persistSearchProcess(owner, "Frontend jobs");
        persistSearchProcess(other, "Data jobs");

        searchProcessRepository.deleteAllByUserId(owner);

        assertThat(countSearchProcessesInDatabase(owner)).isZero();
        assertThat(countSearchProcessesInDatabase(other)).isEqualTo(1);
    }

    @Test
    void deleteAllByUserId_userWithoutProcesses_changesNothing() {
        Long withoutProcesses = persistUser("owner@example.com");
        Long other = persistUser("other@example.com");
        persistSearchProcess(other, "Backend jobs");

        assertThatCode(() -> searchProcessRepository.deleteAllByUserId(withoutProcesses)).doesNotThrowAnyException();

        assertThat(countSearchProcessesInDatabase(other)).isEqualTo(1);
    }

    // Inserted with SQL so this module's tests don't depend on the authentication module's User entity.
    private Long persistUser(String email) {
        Number id = (Number) entityManager.getEntityManager()
                .createNativeQuery("""
                        insert into user_account (public_id, email, password_hash, created_at, updated_at)
                        values (:publicId, :email, 'hashed-password', now(), now())
                        returning id""")
                .setParameter("publicId", UUID.randomUUID())
                .setParameter("email", email)
                .getSingleResult();
        return id.longValue();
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

    private void setCreatedAt(SearchProcess searchProcess, Instant createdAt) {
        entityManager.getEntityManager()
                .createNativeQuery("update search_process set created_at = :createdAt where id = :id")
                .setParameter("createdAt", createdAt)
                .setParameter("id", searchProcess.getId())
                .executeUpdate();
    }

    private long countSearchProcessesInDatabase(Long userId) {
        Number count = (Number) entityManager.getEntityManager()
                .createNativeQuery("select count(*) from search_process where user_account_id = :userId")
                .setParameter("userId", userId)
                .getSingleResult();
        return count.longValue();
    }
}
