package com.joblens.analysis.domain.repository;

import com.joblens.analysis.domain.entity.Analysis;
import com.joblens.analysis.domain.entity.AnalysisId;
import com.joblens.analysis.domain.entity.AnalysisResult;
import com.joblens.support.JpaSliceTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.dao.DataIntegrityViolationException;

import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static com.joblens.support.SqlFixtures.countWhere;
import static com.joblens.support.SqlFixtures.persistSearchProcess;
import static com.joblens.support.SqlFixtures.persistUser;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@JpaSliceTest
class AnalysisRepositoryTest {

    private static final AnalysisResult RESULT = new AnalysisResult(
            "Encaja con el puesto de backend",
            "Destaca tu experiencia con Spring Boot",
            "Cinco años con Java",
            "Sin experiencia con Kubernetes",
            "Añade tus proyectos con PostgreSQL");

    @Autowired
    private AnalysisRepository analysisRepository;

    @Autowired
    private TestEntityManager entityManager;

    private Long userId;

    @BeforeEach
    void setUp() {
        userId = persistUser(entityManager, "owner@example.com");
    }

    // saveAndFlush

    @Test
    void saveAndFlush_newAnalysis_storesResultAsJsonAndReadsItBack() {
        Long searchProcessId = persistSearchProcess(entityManager, userId, "Backend jobs");
        Long offerId = persistOffer();
        Long configurationId = persistConfiguration(searchProcessId);
        Long cvId = persistCv();

        analysisRepository.saveAndFlush(new Analysis(searchProcessId, offerId, configurationId, cvId, RESULT));
        entityManager.clear();

        Analysis loaded = analysisRepository
                .findById(new AnalysisId(searchProcessId, offerId, configurationId, cvId)).orElseThrow();
        assertThat(loaded.getResult()).isEqualTo(RESULT);
        assertThat(loaded.getCreatedAt()).isNotNull();
        assertThat(jsonbField(searchProcessId, "cvGaps")).isEqualTo("Sin experiencia con Kubernetes");
    }

    // clear() leaves the persistence context empty, as in a new request, so the insert reaches the database.
    @Test
    void saveAndFlush_existingKey_throwsDataIntegrityViolationWithUniqueViolationSqlState() {
        Long searchProcessId = persistSearchProcess(entityManager, userId, "Backend jobs");
        Long offerId = persistOffer();
        Long configurationId = persistConfiguration(searchProcessId);
        Long cvId = persistCv();
        analysisRepository.saveAndFlush(new Analysis(searchProcessId, offerId, configurationId, cvId, RESULT));
        entityManager.clear();

        assertThatThrownBy(() -> analysisRepository.saveAndFlush(
                new Analysis(searchProcessId, offerId, configurationId, cvId, RESULT)))
                .isInstanceOf(DataIntegrityViolationException.class)
                .satisfies(e -> assertThat(sqlStates(e)).contains("23505"));
    }

    @Test
    void saveAndFlush_sameProcessOfferAndConfigurationWithOtherCv_insertsSecondRow() {
        Long searchProcessId = persistSearchProcess(entityManager, userId, "Backend jobs");
        Long offerId = persistOffer();
        Long configurationId = persistConfiguration(searchProcessId);
        Long cvId = persistCv();
        Long otherCvId = persistCv();
        analysisRepository.saveAndFlush(new Analysis(searchProcessId, offerId, configurationId, cvId, RESULT));
        entityManager.clear();

        analysisRepository.saveAndFlush(new Analysis(searchProcessId, offerId, configurationId, otherCvId, RESULT));

        assertThat(countRowsInDatabase(searchProcessId)).isEqualTo(2);
    }

    // findAllBySearchProcessIdAndOfferIdOrderByCreatedAtDesc

    // Fixed timestamps that disagree with the key order, so the result depends only on created_at.
    @Test
    void findAllBySearchProcessIdAndOfferIdOrderByCreatedAtDesc_rowsOfSeveralProcessesAndOffers_returnsOnlyThoseNewestFirst() {
        Long searchProcessId = persistSearchProcess(entityManager, userId, "Backend jobs");
        Long otherSearchProcessId = persistSearchProcess(entityManager, userId, "Frontend jobs");
        Long offerId = persistOffer();
        Long otherOfferId = persistOffer();
        Long configurationId = persistConfiguration(searchProcessId);
        Long newerConfigurationId = persistConfiguration(searchProcessId);
        Long cvId = persistCv();
        Long otherCvId = persistCv();
        persistAnalysis(searchProcessId, offerId, configurationId, cvId, Instant.parse("2026-01-01T00:00:00Z"));
        persistAnalysis(searchProcessId, offerId, newerConfigurationId, cvId, Instant.parse("2026-01-03T00:00:00Z"));
        persistAnalysis(searchProcessId, offerId, configurationId, otherCvId, Instant.parse("2026-01-02T00:00:00Z"));
        persistAnalysis(searchProcessId, otherOfferId, configurationId, cvId, Instant.parse("2026-01-04T00:00:00Z"));
        persistAnalysis(otherSearchProcessId, offerId, persistConfiguration(otherSearchProcessId), cvId,
                Instant.parse("2026-01-05T00:00:00Z"));
        entityManager.clear();

        assertThat(analysisRepository.findAllBySearchProcessIdAndOfferIdOrderByCreatedAtDesc(searchProcessId, offerId))
                .extracting(Analysis::getId)
                .containsExactly(
                        new AnalysisId(searchProcessId, offerId, newerConfigurationId, cvId),
                        new AnalysisId(searchProcessId, offerId, configurationId, otherCvId),
                        new AnalysisId(searchProcessId, offerId, configurationId, cvId));
    }

    // Inserted in ascending key order, so the result does not depend on insertion order.
    @Test
    void findAllBySearchProcessIdAndOfferIdOrderByCreatedAtDesc_sameCreatedAt_ordersByConfigurationThenCvDesc() {
        Long searchProcessId = persistSearchProcess(entityManager, userId, "Backend jobs");
        Long offerId = persistOffer();
        Long configurationId = persistConfiguration(searchProcessId);
        Long higherConfigurationId = persistConfiguration(searchProcessId);
        Long cvId = persistCv();
        Long higherCvId = persistCv();
        Instant sameCreatedAt = Instant.parse("2026-01-01T00:00:00Z");
        persistAnalysis(searchProcessId, offerId, configurationId, cvId, sameCreatedAt);
        persistAnalysis(searchProcessId, offerId, configurationId, higherCvId, sameCreatedAt);
        persistAnalysis(searchProcessId, offerId, higherConfigurationId, cvId, sameCreatedAt);
        entityManager.clear();

        assertThat(analysisRepository.findAllBySearchProcessIdAndOfferIdOrderByCreatedAtDesc(searchProcessId, offerId))
                .extracting(Analysis::getId)
                .containsExactly(
                        new AnalysisId(searchProcessId, offerId, higherConfigurationId, cvId),
                        new AnalysisId(searchProcessId, offerId, configurationId, higherCvId),
                        new AnalysisId(searchProcessId, offerId, configurationId, cvId));
    }

    @Test
    void findAllBySearchProcessIdAndOfferIdOrderByCreatedAtDesc_noAnalyses_returnsEmptyList() {
        Long searchProcessId = persistSearchProcess(entityManager, userId, "Backend jobs");
        Long offerId = persistOffer();

        assertThat(analysisRepository.findAllBySearchProcessIdAndOfferIdOrderByCreatedAtDesc(searchProcessId, offerId))
                .isEmpty();
    }

    // deleteAllBySearchProcessIds

    @Test
    void deleteAllBySearchProcessIds_oneProcess_deletesOnlyThatProcessRows() {
        Long searchProcessId = persistSearchProcess(entityManager, userId, "Backend jobs");
        Long otherSearchProcessId = persistSearchProcess(entityManager, userId, "Frontend jobs");
        Long offerId = persistOffer();
        Long cvId = persistCv();
        persistAnalysis(searchProcessId, offerId, persistConfiguration(searchProcessId), cvId);
        persistAnalysis(searchProcessId, offerId, persistConfiguration(searchProcessId), cvId);
        persistAnalysis(otherSearchProcessId, offerId, persistConfiguration(otherSearchProcessId), cvId);

        analysisRepository.deleteAllBySearchProcessIds(List.of(searchProcessId));

        assertThat(countRowsInDatabase(searchProcessId)).isZero();
        assertThat(countRowsInDatabase(otherSearchProcessId)).isEqualTo(1);
    }

    @Test
    void deleteAllBySearchProcessIds_rowsOfSeveralProcesses_deletesOnlyThoseProcessesRows() {
        Long backendProcess = persistSearchProcess(entityManager, userId, "Backend jobs");
        Long frontendProcess = persistSearchProcess(entityManager, userId, "Frontend jobs");
        Long otherProcess = persistSearchProcess(entityManager, userId, "Data jobs");
        Long offerId = persistOffer();
        Long cvId = persistCv();
        persistAnalysis(backendProcess, offerId, persistConfiguration(backendProcess), cvId);
        persistAnalysis(frontendProcess, offerId, persistConfiguration(frontendProcess), cvId);
        persistAnalysis(otherProcess, offerId, persistConfiguration(otherProcess), cvId);

        analysisRepository.deleteAllBySearchProcessIds(List.of(backendProcess, frontendProcess));

        assertThat(countRowsInDatabase(backendProcess)).isZero();
        assertThat(countRowsInDatabase(frontendProcess)).isZero();
        assertThat(countRowsInDatabase(otherProcess)).isEqualTo(1);
    }

    @Test
    void deleteAllBySearchProcessIds_analysedProcess_keepsOfferConfigurationAndCv() {
        Long searchProcessId = persistSearchProcess(entityManager, userId, "Backend jobs");
        Long offerId = persistOffer();
        Long configurationId = persistConfiguration(searchProcessId);
        Long cvId = persistCv();
        persistAnalysis(searchProcessId, offerId, configurationId, cvId);

        analysisRepository.deleteAllBySearchProcessIds(List.of(searchProcessId));

        assertThat(countWhere(entityManager, "offer", "id", offerId)).isEqualTo(1);
        assertThat(countWhere(entityManager, "configuration", "id", configurationId)).isEqualTo(1);
        assertThat(countWhere(entityManager, "cv", "id", cvId)).isEqualTo(1);
    }

    // deleteAllByOfferIds

    @Test
    void deleteAllByOfferIds_rowsOfSeveralOffersAndProcesses_deletesThoseOffersRowsInEveryProcess() {
        Long backendProcess = persistSearchProcess(entityManager, userId, "Backend jobs");
        Long frontendProcess = persistSearchProcess(entityManager, userId, "Frontend jobs");
        Long backendConfigurationId = persistConfiguration(backendProcess);
        Long frontendConfigurationId = persistConfiguration(frontendProcess);
        Long offerId = persistOffer();
        Long otherOfferId = persistOffer();
        Long keptOfferId = persistOffer();
        Long cvId = persistCv();
        persistAnalysis(backendProcess, offerId, backendConfigurationId, cvId);
        persistAnalysis(frontendProcess, offerId, frontendConfigurationId, cvId);
        persistAnalysis(backendProcess, otherOfferId, backendConfigurationId, cvId);
        persistAnalysis(backendProcess, keptOfferId, backendConfigurationId, cvId);
        persistAnalysis(frontendProcess, keptOfferId, frontendConfigurationId, cvId);

        analysisRepository.deleteAllByOfferIds(List.of(offerId, otherOfferId));

        assertThat(countWhere(entityManager, "analysis", "offer_id", offerId)).isZero();
        assertThat(countWhere(entityManager, "analysis", "offer_id", otherOfferId)).isZero();
        assertThat(countWhere(entityManager, "analysis", "offer_id", keptOfferId)).isEqualTo(2);
    }

    private static List<String> sqlStates(Throwable exception) {
        List<String> states = new ArrayList<>();
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            if (cause instanceof SQLException sqlException) {
                states.add(sqlException.getSQLState());
            }
        }
        return states;
    }

    private long countRowsInDatabase(Long searchProcessId) {
        return countWhere(entityManager, "analysis", "search_process_id", searchProcessId);
    }

    // Reads the stored column with a JSONB operator, so it checks the database value, not only the Java mapping.
    private String jsonbField(Long searchProcessId, String field) {
        return (String) entityManager.getEntityManager()
                .createNativeQuery("select result ->> :field from analysis where search_process_id = :searchProcessId")
                .setParameter("field", field)
                .setParameter("searchProcessId", searchProcessId)
                .getSingleResult();
    }

    private void persistAnalysis(Long searchProcessId, Long offerId, Long configurationId, Long cvId) {
        entityManager.persistAndFlush(new Analysis(searchProcessId, offerId, configurationId, cvId, RESULT));
    }

    // Overwrites the created_at that @CreationTimestamp set, so the test controls the order.
    private void persistAnalysis(Long searchProcessId, Long offerId, Long configurationId, Long cvId,
                                 Instant createdAt) {
        persistAnalysis(searchProcessId, offerId, configurationId, cvId);
        entityManager.getEntityManager()
                .createNativeQuery("""
                        update analysis set created_at = :createdAt
                        where search_process_id = :searchProcessId and offer_id = :offerId
                          and configuration_id = :configurationId and cv_id = :cvId""")
                .setParameter("createdAt", createdAt)
                .setParameter("searchProcessId", searchProcessId)
                .setParameter("offerId", offerId)
                .setParameter("configurationId", configurationId)
                .setParameter("cvId", cvId)
                .executeUpdate();
    }

    // Inserted with SQL so this module's tests don't depend on the configuration module's Configuration entity.
    private Long persistConfiguration(Long searchProcessId) {
        Number id = (Number) entityManager.getEntityManager()
                .createNativeQuery("""
                        insert into configuration (public_id, name, job_position, search_process_id, created_at)
                        values (:publicId, 'Backend search', 'Java developer', :searchProcessId, now())
                        returning id""")
                .setParameter("publicId", UUID.randomUUID())
                .setParameter("searchProcessId", searchProcessId)
                .getSingleResult();
        return id.longValue();
    }

    // Inserted with SQL so this module's tests don't depend on the offer module's Offer entity.
    private Long persistOffer() {
        Number id = (Number) entityManager.getEntityManager()
                .createNativeQuery("""
                        insert into offer (public_id, title, description, url, technologies, work_mode,
                                           job_platform, advertiser, publication_date, created_at)
                        values (:publicId, 'Java developer', 'Description', :url, 'Java', 'REMOTE',
                                'Get on Board', 'Acme', now(), now())
                        returning id""")
                .setParameter("publicId", UUID.randomUUID())
                .setParameter("url", "https://jobs.example.com/" + UUID.randomUUID())
                .getSingleResult();
        return id.longValue();
    }

    // Inserted with SQL so this module's tests don't depend on the cv module's Cv entity.
    private Long persistCv() {
        Number id = (Number) entityManager.getEntityManager()
                .createNativeQuery("""
                        insert into cv (public_id, file_name, content, storage_key, user_account_id, created_at)
                        values (:publicId, 'cv.pdf', 'CV text', :storageKey, :userId, now())
                        returning id""")
                .setParameter("publicId", UUID.randomUUID())
                .setParameter("storageKey", "cvs/" + UUID.randomUUID())
                .setParameter("userId", userId)
                .getSingleResult();
        return id.longValue();
    }
}
