package com.joblens.offer.domain.repository;

import com.joblens.offer.domain.entity.Offer;
import com.joblens.offer.domain.entity.SearchProcessOffer;
import com.joblens.offer.domain.entity.WorkMode;
import com.joblens.support.JpaSliceTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.data.domain.Limit;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static com.joblens.support.SqlFixtures.countWhere;
import static com.joblens.support.SqlFixtures.persistSearchProcess;
import static com.joblens.support.SqlFixtures.persistUser;
import static com.joblens.support.SqlFixtures.setCreatedAt;
import static org.assertj.core.api.Assertions.assertThat;

@JpaSliceTest
class OfferRepositoryTest {

    private static final Instant CUTOFF = Instant.parse("2026-06-01T00:00:00Z");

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

    // findIdsCreatedBeforeWithoutEvaluationsSince

    // Every offer was published before the cutoff: only when it was stored here (created_at) counts.
    @Test
    void findIdsCreatedBeforeWithoutEvaluationsSince_offersWithoutEvaluationsStoredBeforeAtAndAfterCutoff_returnsOnlyThoseStoredBeforeLowestIdFirst() {
        Offer oldest = persistOfferStoredAt(CUTOFF.minus(30, ChronoUnit.DAYS));
        persistOfferStoredAt(CUTOFF);
        persistOfferStoredAt(CUTOFF.plus(1, ChronoUnit.DAYS));
        Offer justBeforeCutoff = persistOfferStoredAt(CUTOFF.minusSeconds(1));

        assertThat(offerRepository.findIdsCreatedBeforeWithoutEvaluationsSince(CUTOFF, Limit.of(10)))
                .containsExactly(oldest.getId(), justBeforeCutoff.getId());
    }

    @Test
    void findIdsCreatedBeforeWithoutEvaluationsSince_oldOfferWithOnlyEvaluationsBeforeCutoff_returnsIt() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(entityManager, owner, "Backend jobs");
        Long otherSearchProcessId = persistSearchProcess(entityManager, owner, "Frontend jobs");
        Offer offer = persistOfferStoredAt(CUTOFF.minus(30, ChronoUnit.DAYS));
        persistEvaluationReceivedAt(searchProcessId, offer, CUTOFF.minus(30, ChronoUnit.DAYS));
        persistEvaluationReceivedAt(otherSearchProcessId, offer, CUTOFF.minusSeconds(1));

        assertThat(offerRepository.findIdsCreatedBeforeWithoutEvaluationsSince(CUTOFF, Limit.of(10)))
                .containsExactly(offer.getId());
    }

    // One evaluation on or after the cutoff, in any process, keeps the offer; one a second earlier does not.
    @Test
    void findIdsCreatedBeforeWithoutEvaluationsSince_oldOffersEvaluatedJustBeforeAtAndAfterCutoff_returnsOnlyTheOneEvaluatedBefore() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(entityManager, owner, "Backend jobs");
        Long otherSearchProcessId = persistSearchProcess(entityManager, owner, "Frontend jobs");
        Offer evaluatedJustBefore = persistOfferStoredAt(CUTOFF.minus(30, ChronoUnit.DAYS));
        persistEvaluationReceivedAt(searchProcessId, evaluatedJustBefore, CUTOFF.minusSeconds(1));
        Offer evaluatedAtCutoff = persistOfferStoredAt(CUTOFF.minus(30, ChronoUnit.DAYS));
        persistEvaluationReceivedAt(searchProcessId, evaluatedAtCutoff, CUTOFF.minus(30, ChronoUnit.DAYS));
        persistEvaluationReceivedAt(otherSearchProcessId, evaluatedAtCutoff, CUTOFF);
        Offer evaluatedAfter = persistOfferStoredAt(CUTOFF.minus(30, ChronoUnit.DAYS));
        persistEvaluationReceivedAt(otherSearchProcessId, evaluatedAfter, CUTOFF.plus(1, ChronoUnit.DAYS));

        assertThat(offerRepository.findIdsCreatedBeforeWithoutEvaluationsSince(CUTOFF, Limit.of(10)))
                .containsExactly(evaluatedJustBefore.getId());
    }

    @Test
    void findIdsCreatedBeforeWithoutEvaluationsSince_moreOffersThanLimit_returnsTheLimitLowestIds() {
        Offer first = persistOfferStoredAt(CUTOFF.minus(1, ChronoUnit.DAYS));
        Offer second = persistOfferStoredAt(CUTOFF.minus(3, ChronoUnit.DAYS));
        persistOfferStoredAt(CUTOFF.minus(2, ChronoUnit.DAYS));

        assertThat(offerRepository.findIdsCreatedBeforeWithoutEvaluationsSince(CUTOFF, Limit.of(2)))
                .containsExactly(first.getId(), second.getId());
    }

    @Test
    void findIdsCreatedBeforeWithoutEvaluationsSince_noOfferStoredBeforeCutoff_returnsEmptyList() {
        persistOfferStoredAt(CUTOFF.plus(1, ChronoUnit.DAYS));

        assertThat(offerRepository.findIdsCreatedBeforeWithoutEvaluationsSince(CUTOFF, Limit.of(10))).isEmpty();
    }

    // deleteAllByIds

    @Test
    void deleteAllByIds_someOffers_deletesOnlyThoseOffers() {
        Long javaOffer = persistOffer("https://jobs.example.com/java").getId();
        Long kotlinOffer = persistOffer("https://jobs.example.com/kotlin").getId();
        Long keptOffer = persistOffer("https://jobs.example.com/go").getId();

        offerRepository.deleteAllByIds(List.of(javaOffer, kotlinOffer));

        assertThat(countWhere(entityManager, "offer", "id", javaOffer)).isZero();
        assertThat(countWhere(entityManager, "offer", "id", kotlinOffer)).isZero();
        assertThat(countWhere(entityManager, "offer", "id", keptOffer)).isEqualTo(1);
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

    // Overwrites the created_at that @CreationTimestamp set.
    private Offer persistOfferStoredAt(Instant storedAt) {
        Offer offer = persistOffer("https://jobs.example.com/" + UUID.randomUUID());
        setCreatedAt(entityManager, "offer", offer.getId(), storedAt);
        return offer;
    }

    // Overwrites the created_at (exposed as receivedAt) that @CreationTimestamp set.
    private void persistEvaluationReceivedAt(Long searchProcessId, Offer offer, Instant receivedAt) {
        Long configurationId = persistConfiguration(searchProcessId);
        entityManager.persistAndFlush(new SearchProcessOffer(searchProcessId, offer.getId(), configurationId,
                new BigDecimal("75.00"), "Encaja con Java"));
        entityManager.getEntityManager()
                .createNativeQuery("""
                        update search_process_offer set created_at = :receivedAt
                        where offer_id = :offerId and configuration_id = :configurationId""")
                .setParameter("receivedAt", receivedAt)
                .setParameter("offerId", offer.getId())
                .setParameter("configurationId", configurationId)
                .executeUpdate();
    }
}
