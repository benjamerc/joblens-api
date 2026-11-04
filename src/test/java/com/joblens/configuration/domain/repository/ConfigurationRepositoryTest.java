package com.joblens.configuration.domain.repository;

import com.joblens.configuration.api.ConfigurationReference;
import com.joblens.configuration.domain.entity.Configuration;
import com.joblens.configuration.domain.entity.WorkMode;
import com.joblens.support.JpaSliceTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static com.joblens.support.SqlFixtures.countWhere;
import static com.joblens.support.SqlFixtures.persistUser;
import static com.joblens.support.SqlFixtures.setCreatedAt;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

@JpaSliceTest
class ConfigurationRepositoryTest {

    private static final String JOB_POSITION = "Backend developer";

    @Autowired
    private ConfigurationRepository configurationRepository;

    @Autowired
    private TestEntityManager entityManager;

    // findBySearchProcessIdOrderByCreatedAtDesc

    @Test
    void findBySearchProcessIdOrderByCreatedAtDesc_configurationsOfSeveralProcesses_returnsOnlyThatProcessConfigurationsNewestFirst() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(owner, "Backend jobs");
        Long otherSearchProcessId = persistSearchProcess(owner, "Frontend jobs");
        Configuration middle = persistConfiguration(searchProcessId, "Middle");
        Configuration newest = persistConfiguration(searchProcessId, "Newest");
        Configuration oldest = persistConfiguration(searchProcessId, "Oldest");
        Configuration othersNewest = persistConfiguration(otherSearchProcessId, "Other");
        // Fixed timestamps, inserted out of order, so the result depends only on ORDER BY.
        setCreatedAt(entityManager, "configuration", middle.getId(), Instant.parse("2026-01-02T00:00:00Z"));
        setCreatedAt(entityManager, "configuration", newest.getId(), Instant.parse("2026-01-03T00:00:00Z"));
        setCreatedAt(entityManager, "configuration", oldest.getId(), Instant.parse("2026-01-01T00:00:00Z"));
        setCreatedAt(entityManager, "configuration", othersNewest.getId(), Instant.parse("2026-01-04T00:00:00Z"));
        entityManager.clear();

        assertThat(configurationRepository.findBySearchProcessIdOrderByCreatedAtDesc(searchProcessId))
                .extracting(Configuration::getName)
                .containsExactly("Newest", "Middle", "Oldest");
    }

    // findByPublicIdAndSearchProcessId

    @Test
    void findByPublicIdAndSearchProcessId_processConfiguration_returnsConfiguration() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(owner, "Backend jobs");
        Configuration configuration = persistConfiguration(searchProcessId, "Java Madrid");
        entityManager.clear();

        assertThat(configurationRepository.findByPublicIdAndSearchProcessId(configuration.getPublicId(),
                searchProcessId))
                .get()
                .extracting(Configuration::getId, Configuration::getName)
                .containsExactly(configuration.getId(), "Java Madrid");
    }

    @Test
    void findByPublicIdAndSearchProcessId_unknownPublicId_returnsEmpty() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(owner, "Backend jobs");
        persistConfiguration(searchProcessId, "Java Madrid");

        assertThat(configurationRepository.findByPublicIdAndSearchProcessId(UUID.randomUUID(), searchProcessId))
                .isEmpty();
    }

    @Test
    void findByPublicIdAndSearchProcessId_otherProcessConfiguration_returnsEmpty() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(owner, "Backend jobs");
        Long otherSearchProcessId = persistSearchProcess(owner, "Frontend jobs");
        Configuration othersConfiguration = persistConfiguration(otherSearchProcessId, "React Madrid");

        assertThat(configurationRepository.findByPublicIdAndSearchProcessId(othersConfiguration.getPublicId(),
                searchProcessId)).isEmpty();
    }

    // findIdByPublicIdAndSearchProcessId

    @Test
    void findIdByPublicIdAndSearchProcessId_processConfiguration_returnsId() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(owner, "Backend jobs");
        Configuration configuration = persistConfiguration(searchProcessId, "Java Madrid");
        entityManager.clear();

        assertThat(configurationRepository.findIdByPublicIdAndSearchProcessId(configuration.getPublicId(),
                searchProcessId)).contains(configuration.getId());
    }

    @Test
    void findIdByPublicIdAndSearchProcessId_otherProcessConfiguration_returnsEmpty() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(owner, "Backend jobs");
        Long otherSearchProcessId = persistSearchProcess(owner, "Frontend jobs");
        Configuration othersConfiguration = persistConfiguration(otherSearchProcessId, "React Madrid");

        assertThat(configurationRepository.findIdByPublicIdAndSearchProcessId(othersConfiguration.getPublicId(),
                searchProcessId)).isEmpty();
    }

    // findPublicIdById

    @Test
    void findPublicIdById_existingConfiguration_returnsPublicId() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(owner, "Backend jobs");
        Configuration configuration = persistConfiguration(searchProcessId, "Java Madrid");
        entityManager.clear();

        assertThat(configurationRepository.findPublicIdById(configuration.getId()))
                .contains(configuration.getPublicId());
    }

    @Test
    void findPublicIdById_unknownId_returnsEmpty() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(owner, "Backend jobs");
        persistConfiguration(searchProcessId, "Java Madrid");

        assertThat(configurationRepository.findPublicIdById(-1L)).isEmpty();
    }

    // findReferencesByIds

    @Test
    void findReferencesByIds_severalConfigurations_returnsOnlyRequestedReferences() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(owner, "Backend jobs");
        Configuration java = persistConfiguration(searchProcessId, "Java Madrid");
        Configuration kotlin = persistConfiguration(searchProcessId, "Kotlin Madrid");
        persistConfiguration(searchProcessId, "Python Madrid");
        entityManager.clear();

        assertThat(configurationRepository.findReferencesByIds(List.of(java.getId(), kotlin.getId(), -1L)))
                .containsExactlyInAnyOrder(
                        new ConfigurationReference(java.getId(), java.getPublicId(), "Java Madrid"),
                        new ConfigurationReference(kotlin.getId(), kotlin.getPublicId(), "Kotlin Madrid"));
    }

    @Test
    void findReferencesByIds_emptyCollection_returnsEmptyList() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(owner, "Backend jobs");
        persistConfiguration(searchProcessId, "Java Madrid");

        assertThat(configurationRepository.findReferencesByIds(List.of())).isEmpty();
    }

    // deleteAllBySearchProcessIds

    @Test
    void deleteAllBySearchProcessIds_configurationsOfSeveralProcesses_deletesOnlyThoseProcessesConfigurations() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long backendProcess = persistSearchProcess(owner, "Backend jobs");
        Long frontendProcess = persistSearchProcess(owner, "Frontend jobs");
        Long otherProcess = persistSearchProcess(owner, "Data jobs");
        persistConfiguration(backendProcess, "Java Madrid");
        persistConfiguration(backendProcess, "Kotlin Madrid");
        persistConfiguration(frontendProcess, "React Madrid");
        persistConfiguration(otherProcess, "Python Madrid");

        configurationRepository.deleteAllBySearchProcessIds(List.of(backendProcess, frontendProcess));

        assertThat(countConfigurationsInDatabase(backendProcess)).isZero();
        assertThat(countConfigurationsInDatabase(frontendProcess)).isZero();
        assertThat(countConfigurationsInDatabase(otherProcess)).isEqualTo(1);
    }

    @Test
    void deleteAllBySearchProcessIds_emptyCollection_changesNothing() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(owner, "Backend jobs");
        persistConfiguration(searchProcessId, "Java Madrid");

        assertThatCode(() -> configurationRepository.deleteAllBySearchProcessIds(List.of()))
                .doesNotThrowAnyException();

        assertThat(countConfigurationsInDatabase(searchProcessId)).isEqualTo(1);
    }

    // Inserted with SQL so this module's tests don't depend on the searchprocess module's SearchProcess entity.
    private Long persistSearchProcess(Long userId, String name) {
        Number id = (Number) entityManager.getEntityManager()
                .createNativeQuery("""
                        insert into search_process (public_id, name, status, user_account_id, created_at, updated_at)
                        values (:publicId, :name, 'ACTIVE', :userId, now(), now())
                        returning id""")
                .setParameter("publicId", UUID.randomUUID())
                .setParameter("name", name)
                .setParameter("userId", userId)
                .getSingleResult();
        return id.longValue();
    }

    private Configuration persistConfiguration(Long searchProcessId, String name) {
        return entityManager.persistAndFlush(new Configuration(searchProcessId, name, null, JOB_POSITION,
                null, null, null, null, WorkMode.REMOTE));
    }

    private long countConfigurationsInDatabase(Long searchProcessId) {
        return countWhere(entityManager, "configuration", "search_process_id", searchProcessId);
    }
}
