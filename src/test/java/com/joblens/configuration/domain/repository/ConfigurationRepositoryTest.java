package com.joblens.configuration.domain.repository;

import com.joblens.configuration.domain.entity.Configuration;
import com.joblens.configuration.domain.entity.WorkMode;
import com.joblens.support.PostgresTestcontainersConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(PostgresTestcontainersConfig.class)
@ActiveProfiles("test")
class ConfigurationRepositoryTest {

    private static final String JOB_POSITION = "Backend developer";

    @Autowired
    private ConfigurationRepository configurationRepository;

    @Autowired
    private TestEntityManager entityManager;

    // findIdByPublicIdAndSearchProcessId

    @Test
    void findIdByPublicIdAndSearchProcessId_processConfiguration_returnsId() {
        Long owner = persistUser("owner@example.com");
        Long searchProcessId = persistSearchProcess(owner, "Backend jobs");
        Configuration configuration = persistConfiguration(searchProcessId, "Java Madrid");
        entityManager.clear();

        assertThat(configurationRepository.findIdByPublicIdAndSearchProcessId(configuration.getPublicId(),
                searchProcessId)).contains(configuration.getId());
    }

    @Test
    void findIdByPublicIdAndSearchProcessId_otherProcessConfiguration_returnsEmpty() {
        Long owner = persistUser("owner@example.com");
        Long searchProcessId = persistSearchProcess(owner, "Backend jobs");
        Long otherSearchProcessId = persistSearchProcess(owner, "Frontend jobs");
        Configuration othersConfiguration = persistConfiguration(otherSearchProcessId, "React Madrid");

        assertThat(configurationRepository.findIdByPublicIdAndSearchProcessId(othersConfiguration.getPublicId(),
                searchProcessId)).isEmpty();
    }

    // findPublicIdById

    @Test
    void findPublicIdById_existingConfiguration_returnsPublicId() {
        Long owner = persistUser("owner@example.com");
        Long searchProcessId = persistSearchProcess(owner, "Backend jobs");
        Configuration configuration = persistConfiguration(searchProcessId, "Java Madrid");
        entityManager.clear();

        assertThat(configurationRepository.findPublicIdById(configuration.getId()))
                .contains(configuration.getPublicId());
    }

    @Test
    void findPublicIdById_unknownId_returnsEmpty() {
        Long owner = persistUser("owner@example.com");
        Long searchProcessId = persistSearchProcess(owner, "Backend jobs");
        persistConfiguration(searchProcessId, "Java Madrid");

        assertThat(configurationRepository.findPublicIdById(-1L)).isEmpty();
    }

    // deleteAllBySearchProcessIds

    @Test
    void deleteAllBySearchProcessIds_configurationsOfSeveralProcesses_deletesOnlyThoseProcessesConfigurations() {
        Long owner = persistUser("owner@example.com");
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
        Long owner = persistUser("owner@example.com");
        Long searchProcessId = persistSearchProcess(owner, "Backend jobs");
        persistConfiguration(searchProcessId, "Java Madrid");

        assertThatCode(() -> configurationRepository.deleteAllBySearchProcessIds(List.of()))
                .doesNotThrowAnyException();

        assertThat(countConfigurationsInDatabase(searchProcessId)).isEqualTo(1);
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
        Number count = (Number) entityManager.getEntityManager()
                .createNativeQuery("select count(*) from configuration where search_process_id = :searchProcessId")
                .setParameter("searchProcessId", searchProcessId)
                .getSingleResult();
        return count.longValue();
    }
}
