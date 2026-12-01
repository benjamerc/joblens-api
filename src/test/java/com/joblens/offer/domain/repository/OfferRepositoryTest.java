package com.joblens.offer.domain.repository;

import com.joblens.offer.domain.entity.Offer;
import com.joblens.offer.domain.entity.SearchProcessOffer;
import com.joblens.offer.domain.entity.WorkMode;
import com.joblens.support.JpaSliceTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static com.joblens.support.SqlFixtures.persistSearchProcess;
import static com.joblens.support.SqlFixtures.persistUser;
import static org.assertj.core.api.Assertions.assertThat;

@JpaSliceTest
class OfferRepositoryTest {

    @Autowired
    private OfferRepository offerRepository;

    @Autowired
    private TestEntityManager entityManager;

    // findByUrl

    @Test
    void findByUrl_existingUrl_returnsThatOffer() {
        Offer offer = persistOffer("https://jobs.example.com/java");
        persistOffer("https://jobs.example.com/kotlin");
        entityManager.clear();

        assertThat(offerRepository.findByUrl("https://jobs.example.com/java"))
                .map(Offer::getId)
                .contains(offer.getId());
    }

    @Test
    void findByUrl_unknownUrl_returnsEmpty() {
        persistOffer("https://jobs.example.com/java");
        entityManager.clear();

        assertThat(offerRepository.findByUrl("https://jobs.example.com/unknown")).isEmpty();
    }

    // findEvaluatedBySearchProcessIdAndPublicId

    @Test
    void findEvaluatedBySearchProcessIdAndPublicId_offerEvaluatedInProcess_returnsThatOffer() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(entityManager, owner, "Backend jobs");
        Offer offer = persistOffer("https://jobs.example.com/java");
        persistEvaluation(searchProcessId, offer);
        entityManager.clear();

        assertThat(offerRepository.findEvaluatedBySearchProcessIdAndPublicId(searchProcessId, offer.getPublicId()))
                .map(Offer::getId)
                .contains(offer.getId());
    }

    // The offer is shared: being evaluated in another process does not make it visible in this one.
    @Test
    void findEvaluatedBySearchProcessIdAndPublicId_offerEvaluatedOnlyInOtherProcess_returnsEmpty() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(entityManager, owner, "Backend jobs");
        Long otherSearchProcessId = persistSearchProcess(entityManager, owner, "Frontend jobs");
        Offer offer = persistOffer("https://jobs.example.com/java");
        persistEvaluation(otherSearchProcessId, offer);
        entityManager.clear();

        assertThat(offerRepository.findEvaluatedBySearchProcessIdAndPublicId(searchProcessId, offer.getPublicId()))
                .isEmpty();
    }

    @Test
    void findEvaluatedBySearchProcessIdAndPublicId_offerNeverEvaluated_returnsEmpty() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(entityManager, owner, "Backend jobs");
        Offer offer = persistOffer("https://jobs.example.com/java");
        entityManager.clear();

        assertThat(offerRepository.findEvaluatedBySearchProcessIdAndPublicId(searchProcessId, offer.getPublicId()))
                .isEmpty();
    }

    @Test
    void findEvaluatedBySearchProcessIdAndPublicId_unknownPublicId_returnsEmpty() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(entityManager, owner, "Backend jobs");
        persistEvaluation(searchProcessId, persistOffer("https://jobs.example.com/java"));
        entityManager.clear();

        assertThat(offerRepository.findEvaluatedBySearchProcessIdAndPublicId(searchProcessId, UUID.randomUUID()))
                .isEmpty();
    }

    private void persistEvaluation(Long searchProcessId, Offer offer) {
        entityManager.persistAndFlush(new SearchProcessOffer(searchProcessId, offer.getId(),
                persistConfiguration(searchProcessId), new BigDecimal("75.00"), "Encaja con Java"));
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

    private Offer persistOffer(String url) {
        return entityManager.persistAndFlush(new Offer("Java developer", "Description", url,
                "Java, Spring Boot", "3-5 years", "Madrid", WorkMode.REMOTE, "LinkedIn", "Acme",
                Instant.parse("2025-12-01T00:00:00Z")));
    }
}
