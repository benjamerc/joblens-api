package com.joblens.offer.domain.repository;

import com.joblens.offer.domain.entity.FavouriteOffer;
import com.joblens.offer.domain.entity.Offer;
import com.joblens.offer.domain.entity.SearchProcessOffer;
import com.joblens.offer.domain.entity.WorkMode;
import com.joblens.offer.domain.service.OfferSort;
import com.joblens.offer.domain.service.OfferSort.Field;
import com.joblens.support.JpaSliceTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.data.domain.Sort;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static com.joblens.support.SqlFixtures.persistSearchProcess;
import static com.joblens.support.SqlFixtures.persistUser;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.springframework.data.domain.Sort.Direction.DESC;

@JpaSliceTest
class SearchProcessOfferRepositoryTest {

    private static final BigDecimal SCORE = new BigDecimal("75.00");
    private static final Sort DEFAULT_SORT = sort(Field.RECEIVED_AT, DESC);

    @Autowired
    private SearchProcessOfferRepository searchProcessOfferRepository;

    @Autowired
    private TestEntityManager entityManager;

    // findLatestBySearchProcessId

    @Test
    void findLatestBySearchProcessId_rowsOfSeveralProcesses_returnsOnlyThatProcessRows() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(entityManager, owner, "Backend jobs");
        Long otherSearchProcessId = persistSearchProcess(entityManager, owner, "Frontend jobs");
        Long configurationId = persistConfiguration(searchProcessId);
        Long otherConfigurationId = persistConfiguration(otherSearchProcessId);
        Offer javaOffer = persistOffer("Java developer");
        Offer reactOffer = persistOffer("React developer");
        persistSearchProcessOffer(searchProcessId, javaOffer.getId(), configurationId, SCORE);
        persistSearchProcessOffer(otherSearchProcessId, reactOffer.getId(), otherConfigurationId, SCORE);
        persistSearchProcessOffer(otherSearchProcessId, javaOffer.getId(), otherConfigurationId, SCORE);
        entityManager.clear();

        assertThat(searchProcessOfferRepository.findLatestBySearchProcessId(searchProcessId, null, DEFAULT_SORT))
                .extracting(row -> row.searchProcessOffer().getId().getSearchProcessId(), row -> row.offer().getTitle())
                .containsExactly(tuple(searchProcessId, "Java developer"));
    }

    @Test
    void findLatestBySearchProcessId_offersWithDifferentCreatedAt_returnsNewestFirst() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(entityManager, owner, "Backend jobs");
        Long configurationId = persistConfiguration(searchProcessId);
        Offer newest = persistOffer("Newest");
        Offer oldest = persistOffer("Oldest");
        Offer middle = persistOffer("Middle");
        SearchProcessOffer newestRow = persistSearchProcessOffer(searchProcessId, newest.getId(), configurationId,
                SCORE);
        SearchProcessOffer oldestRow = persistSearchProcessOffer(searchProcessId, oldest.getId(), configurationId,
                SCORE);
        SearchProcessOffer middleRow = persistSearchProcessOffer(searchProcessId, middle.getId(), configurationId,
                SCORE);
        // Fixed timestamps that disagree with the offer id order, so the result depends only on created_at.
        setCreatedAt(newestRow, Instant.parse("2026-01-03T00:00:00Z"));
        setCreatedAt(oldestRow, Instant.parse("2026-01-01T00:00:00Z"));
        setCreatedAt(middleRow, Instant.parse("2026-01-02T00:00:00Z"));
        entityManager.clear();

        assertThat(searchProcessOfferRepository.findLatestBySearchProcessId(searchProcessId, null, DEFAULT_SORT))
                .extracting(row -> row.offer().getTitle())
                .containsExactly("Newest", "Middle", "Oldest");
    }

    @Test
    void findLatestBySearchProcessId_offersWithSameCreatedAt_ordersByOfferIdDesc() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(entityManager, owner, "Backend jobs");
        Long configurationId = persistConfiguration(searchProcessId);
        Offer first = persistOffer("First");
        Offer second = persistOffer("Second");
        SearchProcessOffer firstRow = persistSearchProcessOffer(searchProcessId, first.getId(), configurationId, SCORE);
        SearchProcessOffer secondRow = persistSearchProcessOffer(searchProcessId, second.getId(), configurationId,
                SCORE);
        Instant sameCreatedAt = Instant.parse("2026-01-01T00:00:00Z");
        setCreatedAt(firstRow, sameCreatedAt);
        setCreatedAt(secondRow, sameCreatedAt);
        entityManager.clear();

        assertThat(searchProcessOfferRepository.findLatestBySearchProcessId(searchProcessId, null, DEFAULT_SORT))
                .extracting(row -> row.offer().getId())
                .containsExactly(second.getId(), first.getId());
    }

    @Test
    void findLatestBySearchProcessId_offerEvaluatedBySeveralConfigurations_returnsOfferOnceWithLatestRow() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(entityManager, owner, "Backend jobs");
        Long olderConfigurationId = persistConfiguration(searchProcessId);
        Long newerConfigurationId = persistConfiguration(searchProcessId);
        Offer offer = persistOffer("Java developer");
        SearchProcessOffer newerRow = persistSearchProcessOffer(searchProcessId, offer.getId(), newerConfigurationId,
                new BigDecimal("90.00"));
        SearchProcessOffer olderRow = persistSearchProcessOffer(searchProcessId, offer.getId(), olderConfigurationId,
                new BigDecimal("60.00"));
        setCreatedAt(newerRow, Instant.parse("2026-01-02T00:00:00Z"));
        setCreatedAt(olderRow, Instant.parse("2026-01-01T00:00:00Z"));
        entityManager.clear();

        List<SearchProcessOfferRow> rows =
                searchProcessOfferRepository.findLatestBySearchProcessId(searchProcessId, null, DEFAULT_SORT);

        assertThat(rows).hasSize(1);
        SearchProcessOffer row = rows.getFirst().searchProcessOffer();
        assertThat(row.getId().getConfigurationId()).isEqualTo(newerConfigurationId);
        assertThat(row.getScore()).isEqualByComparingTo("90.00");
        assertThat(row.getCreatedAt()).isEqualTo(Instant.parse("2026-01-02T00:00:00Z"));
    }

    @Test
    void findLatestBySearchProcessId_offerRowsWithSameCreatedAt_returnsOfferOnceWithHigherConfigurationId() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(entityManager, owner, "Backend jobs");
        Long lowerConfigurationId = persistConfiguration(searchProcessId);
        Long higherConfigurationId = persistConfiguration(searchProcessId);
        Offer offer = persistOffer("Java developer");
        // The higher configuration id is inserted first, so the result does not depend on insertion order.
        SearchProcessOffer higherRow = persistSearchProcessOffer(searchProcessId, offer.getId(), higherConfigurationId,
                new BigDecimal("90.00"));
        SearchProcessOffer lowerRow = persistSearchProcessOffer(searchProcessId, offer.getId(), lowerConfigurationId,
                new BigDecimal("60.00"));
        Instant sameCreatedAt = Instant.parse("2026-01-01T00:00:00Z");
        setCreatedAt(higherRow, sameCreatedAt);
        setCreatedAt(lowerRow, sameCreatedAt);
        entityManager.clear();

        List<SearchProcessOfferRow> rows =
                searchProcessOfferRepository.findLatestBySearchProcessId(searchProcessId, null, DEFAULT_SORT);

        assertThat(rows).hasSize(1);
        SearchProcessOffer row = rows.getFirst().searchProcessOffer();
        assertThat(row.getId().getConfigurationId()).isEqualTo(higherConfigurationId);
        assertThat(row.getScore()).isEqualByComparingTo("90.00");
    }

    @Test
    void findLatestBySearchProcessId_noOffers_returnsEmptyList() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(entityManager, owner, "Backend jobs");

        assertThat(searchProcessOfferRepository.findLatestBySearchProcessId(searchProcessId, null, DEFAULT_SORT))
                .isEmpty();
    }

    @Test
    void findLatestBySearchProcessId_offerRow_returnsOfferAndSearchProcessOffer() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(entityManager, owner, "Backend jobs");
        Long configurationId = persistConfiguration(searchProcessId);
        Offer offer = persistOffer("Java developer");
        SearchProcessOffer searchProcessOffer = persistSearchProcessOffer(searchProcessId, offer.getId(),
                configurationId, new BigDecimal("87.50"));
        // Read rows are stored with is_unread = false; the default is true.
        markAsRead(searchProcessOffer);
        entityManager.clear();

        List<SearchProcessOfferRow> rows =
                searchProcessOfferRepository.findLatestBySearchProcessId(searchProcessId, null, DEFAULT_SORT);

        assertThat(rows).hasSize(1);
        SearchProcessOfferRow row = rows.getFirst();
        assertThat(row.offer().getPublicId()).isEqualTo(offer.getPublicId());
        assertThat(row.offer().getTitle()).isEqualTo("Java developer");
        assertThat(row.searchProcessOffer().getScore()).isEqualByComparingTo("87.50");
        assertThat(row.searchProcessOffer().isUnread()).isFalse();
    }

    @Test
    void findLatestBySearchProcessId_nullFavouriteFilter_returnsAllOffersNewestFirstWithFavouriteFlag() {
        Long searchProcessId = persistProcessWithAlternatingFavourites();

        assertThat(searchProcessOfferRepository.findLatestBySearchProcessId(searchProcessId, null, DEFAULT_SORT))
                .extracting(row -> row.offer().getTitle(), SearchProcessOfferRow::favourite)
                .containsExactly(
                        tuple("Newest", true),
                        tuple("Second", false),
                        tuple("Third", true),
                        tuple("Oldest", false));
    }

    @Test
    void findLatestBySearchProcessId_trueFavouriteFilter_returnsOnlyFavouriteOffersNewestFirst() {
        Long searchProcessId = persistProcessWithAlternatingFavourites();

        assertThat(searchProcessOfferRepository.findLatestBySearchProcessId(searchProcessId, true, DEFAULT_SORT))
                .extracting(row -> row.offer().getTitle(), SearchProcessOfferRow::favourite)
                .containsExactly(tuple("Newest", true), tuple("Third", true));
    }

    @Test
    void findLatestBySearchProcessId_falseFavouriteFilter_returnsOnlyNonFavouriteOffersNewestFirst() {
        Long searchProcessId = persistProcessWithAlternatingFavourites();

        assertThat(searchProcessOfferRepository.findLatestBySearchProcessId(searchProcessId, false, DEFAULT_SORT))
                .extracting(row -> row.offer().getTitle(), SearchProcessOfferRow::favourite)
                .containsExactly(tuple("Second", false), tuple("Oldest", false));
    }

    @Test
    void findLatestBySearchProcessId_favouriteOfferEvaluatedBySeveralConfigurations_returnsOfferOnceWithLatestRow() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(entityManager, owner, "Backend jobs");
        Long olderConfigurationId = persistConfiguration(searchProcessId);
        Long newerConfigurationId = persistConfiguration(searchProcessId);
        Offer offer = persistOffer("Java developer");
        SearchProcessOffer newerRow = persistSearchProcessOffer(searchProcessId, offer.getId(), newerConfigurationId,
                SCORE);
        SearchProcessOffer olderRow = persistSearchProcessOffer(searchProcessId, offer.getId(), olderConfigurationId,
                SCORE);
        setCreatedAt(newerRow, Instant.parse("2026-01-02T00:00:00Z"));
        setCreatedAt(olderRow, Instant.parse("2026-01-01T00:00:00Z"));
        persistFavourite(searchProcessId, offer.getId());
        entityManager.clear();

        assertThat(searchProcessOfferRepository.findLatestBySearchProcessId(searchProcessId, true, DEFAULT_SORT))
                .extracting(row -> row.searchProcessOffer().getId().getConfigurationId(),
                        SearchProcessOfferRow::favourite)
                .containsExactly(tuple(newerConfigurationId, true));
    }

    // The mark belongs to the (process, offer) pair, so no evaluation of a favourite offer is non-favourite.
    @Test
    void findLatestBySearchProcessId_falseFilterAndFavouriteOfferEvaluatedBySeveralConfigurations_returnsEmptyList() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(entityManager, owner, "Backend jobs");
        Long olderConfigurationId = persistConfiguration(searchProcessId);
        Long newerConfigurationId = persistConfiguration(searchProcessId);
        Offer offer = persistOffer("Java developer");
        SearchProcessOffer newerRow = persistSearchProcessOffer(searchProcessId, offer.getId(), newerConfigurationId,
                SCORE);
        SearchProcessOffer olderRow = persistSearchProcessOffer(searchProcessId, offer.getId(), olderConfigurationId,
                SCORE);
        setCreatedAt(newerRow, Instant.parse("2026-01-02T00:00:00Z"));
        setCreatedAt(olderRow, Instant.parse("2026-01-01T00:00:00Z"));
        persistFavourite(searchProcessId, offer.getId());
        entityManager.clear();

        assertThat(searchProcessOfferRepository.findLatestBySearchProcessId(searchProcessId, false, DEFAULT_SORT))
                .isEmpty();
    }

    @Test
    void findLatestBySearchProcessId_offerFavouriteOnlyInOtherProcess_returnsOfferAsNotFavourite() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(entityManager, owner, "Backend jobs");
        Long otherSearchProcessId = persistSearchProcess(entityManager, owner, "Frontend jobs");
        Long configurationId = persistConfiguration(searchProcessId);
        Long otherConfigurationId = persistConfiguration(otherSearchProcessId);
        Offer offer = persistOffer("Java developer");
        persistSearchProcessOffer(searchProcessId, offer.getId(), configurationId, SCORE);
        persistSearchProcessOffer(otherSearchProcessId, offer.getId(), otherConfigurationId, SCORE);
        persistFavourite(otherSearchProcessId, offer.getId());
        entityManager.clear();

        assertThat(searchProcessOfferRepository.findLatestBySearchProcessId(searchProcessId, null, DEFAULT_SORT))
                .extracting(row -> row.offer().getTitle(), SearchProcessOfferRow::favourite)
                .containsExactly(tuple("Java developer", false));
    }

    // findAllBySearchProcessIdAndOfferPublicIdOrderByCreatedAtDesc

    @Test
    void findAllBySearchProcessIdAndOfferPublicIdOrderByCreatedAtDesc_rowsOfSeveralProcessesAndOffers_returnsOnlyThatOfferRowsInThatProcess() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(entityManager, owner, "Backend jobs");
        Long otherSearchProcessId = persistSearchProcess(entityManager, owner, "Frontend jobs");
        Long configurationId = persistConfiguration(searchProcessId);
        Long otherConfigurationId = persistConfiguration(otherSearchProcessId);
        Offer javaOffer = persistOffer("Java developer");
        Offer kotlinOffer = persistOffer("Kotlin developer");
        persistSearchProcessOffer(searchProcessId, javaOffer.getId(), configurationId, SCORE);
        persistSearchProcessOffer(searchProcessId, kotlinOffer.getId(), configurationId, SCORE);
        persistSearchProcessOffer(otherSearchProcessId, javaOffer.getId(), otherConfigurationId, SCORE);
        entityManager.clear();

        assertThat(searchProcessOfferRepository.findAllBySearchProcessIdAndOfferPublicIdOrderByCreatedAtDesc(
                searchProcessId, javaOffer.getPublicId()))
                .extracting(row -> row.searchProcessOffer().getId().getSearchProcessId(), row -> row.offer().getTitle())
                .containsExactly(tuple(searchProcessId, "Java developer"));
    }

    @Test
    void findAllBySearchProcessIdAndOfferPublicIdOrderByCreatedAtDesc_evaluationsWithDifferentCreatedAt_returnsNewestFirst() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(entityManager, owner, "Backend jobs");
        Long newestConfigurationId = persistConfiguration(searchProcessId);
        Long oldestConfigurationId = persistConfiguration(searchProcessId);
        Long middleConfigurationId = persistConfiguration(searchProcessId);
        Offer offer = persistOffer("Java developer");
        SearchProcessOffer newestRow = persistSearchProcessOffer(searchProcessId, offer.getId(),
                newestConfigurationId, SCORE);
        SearchProcessOffer oldestRow = persistSearchProcessOffer(searchProcessId, offer.getId(),
                oldestConfigurationId, SCORE);
        SearchProcessOffer middleRow = persistSearchProcessOffer(searchProcessId, offer.getId(),
                middleConfigurationId, SCORE);
        // Fixed timestamps that disagree with the configuration id order, so the result depends only on created_at.
        setCreatedAt(newestRow, Instant.parse("2026-01-03T00:00:00Z"));
        setCreatedAt(oldestRow, Instant.parse("2026-01-01T00:00:00Z"));
        setCreatedAt(middleRow, Instant.parse("2026-01-02T00:00:00Z"));
        entityManager.clear();

        assertThat(searchProcessOfferRepository.findAllBySearchProcessIdAndOfferPublicIdOrderByCreatedAtDesc(
                searchProcessId, offer.getPublicId()))
                .extracting(row -> row.searchProcessOffer().getId().getConfigurationId())
                .containsExactly(newestConfigurationId, middleConfigurationId, oldestConfigurationId);
    }

    @Test
    void findAllBySearchProcessIdAndOfferPublicIdOrderByCreatedAtDesc_evaluationsWithSameCreatedAt_ordersByConfigurationIdDesc() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(entityManager, owner, "Backend jobs");
        Long lowerConfigurationId = persistConfiguration(searchProcessId);
        Long higherConfigurationId = persistConfiguration(searchProcessId);
        Offer offer = persistOffer("Java developer");
        // The lower configuration id is inserted first, so the result does not depend on insertion order.
        SearchProcessOffer lowerRow = persistSearchProcessOffer(searchProcessId, offer.getId(), lowerConfigurationId,
                SCORE);
        SearchProcessOffer higherRow = persistSearchProcessOffer(searchProcessId, offer.getId(), higherConfigurationId,
                SCORE);
        Instant sameCreatedAt = Instant.parse("2026-01-01T00:00:00Z");
        setCreatedAt(lowerRow, sameCreatedAt);
        setCreatedAt(higherRow, sameCreatedAt);
        entityManager.clear();

        assertThat(searchProcessOfferRepository.findAllBySearchProcessIdAndOfferPublicIdOrderByCreatedAtDesc(
                searchProcessId, offer.getPublicId()))
                .extracting(row -> row.searchProcessOffer().getId().getConfigurationId())
                .containsExactly(higherConfigurationId, lowerConfigurationId);
    }

    @Test
    void findAllBySearchProcessIdAndOfferPublicIdOrderByCreatedAtDesc_unknownOffer_returnsEmptyList() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(entityManager, owner, "Backend jobs");
        Long configurationId = persistConfiguration(searchProcessId);
        Offer offer = persistOffer("Java developer");
        persistSearchProcessOffer(searchProcessId, offer.getId(), configurationId, SCORE);
        entityManager.clear();

        assertThat(searchProcessOfferRepository.findAllBySearchProcessIdAndOfferPublicIdOrderByCreatedAtDesc(
                searchProcessId, UUID.randomUUID()))
                .isEmpty();
    }

    @Test
    void findAllBySearchProcessIdAndOfferPublicIdOrderByCreatedAtDesc_favouriteOfferWithSeveralEvaluations_marksEveryRowFavourite() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(entityManager, owner, "Backend jobs");
        Long olderConfigurationId = persistConfiguration(searchProcessId);
        Long newerConfigurationId = persistConfiguration(searchProcessId);
        Offer offer = persistOffer("Java developer");
        persistSearchProcessOffer(searchProcessId, offer.getId(), olderConfigurationId, SCORE);
        persistSearchProcessOffer(searchProcessId, offer.getId(), newerConfigurationId, SCORE);
        persistFavourite(searchProcessId, offer.getId());
        entityManager.clear();

        assertThat(searchProcessOfferRepository.findAllBySearchProcessIdAndOfferPublicIdOrderByCreatedAtDesc(
                searchProcessId, offer.getPublicId()))
                .extracting(SearchProcessOfferRow::favourite)
                .containsExactly(true, true);
    }

    @Test
    void findAllBySearchProcessIdAndOfferPublicIdOrderByCreatedAtDesc_offerFavouriteOnlyInOtherProcess_marksEveryRowNotFavourite() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(entityManager, owner, "Backend jobs");
        Long otherSearchProcessId = persistSearchProcess(entityManager, owner, "Frontend jobs");
        Long olderConfigurationId = persistConfiguration(searchProcessId);
        Long newerConfigurationId = persistConfiguration(searchProcessId);
        Long otherConfigurationId = persistConfiguration(otherSearchProcessId);
        Offer offer = persistOffer("Java developer");
        persistSearchProcessOffer(searchProcessId, offer.getId(), olderConfigurationId, SCORE);
        persistSearchProcessOffer(searchProcessId, offer.getId(), newerConfigurationId, SCORE);
        persistSearchProcessOffer(otherSearchProcessId, offer.getId(), otherConfigurationId, SCORE);
        persistFavourite(otherSearchProcessId, offer.getId());
        entityManager.clear();

        assertThat(searchProcessOfferRepository.findAllBySearchProcessIdAndOfferPublicIdOrderByCreatedAtDesc(
                searchProcessId, offer.getPublicId()))
                .extracting(SearchProcessOfferRow::favourite)
                .containsExactly(false, false);
    }

    // findEvaluatedOfferId

    @Test
    void findEvaluatedOfferId_offerWithOneEvaluation_returnsOfferId() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(entityManager, owner, "Backend jobs");
        Long configurationId = persistConfiguration(searchProcessId);
        Offer offer = persistOffer("Java developer");
        persistSearchProcessOffer(searchProcessId, offer.getId(), configurationId, SCORE);
        entityManager.clear();

        assertThat(searchProcessOfferRepository.findEvaluatedOfferId(searchProcessId, offer.getPublicId()))
                .contains(offer.getId());
    }

    // Without distinct, the query would return one id per evaluation and Optional would fail.
    @Test
    void findEvaluatedOfferId_offerWithSeveralEvaluations_returnsOfferIdOnce() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(entityManager, owner, "Backend jobs");
        Long firstConfigurationId = persistConfiguration(searchProcessId);
        Long secondConfigurationId = persistConfiguration(searchProcessId);
        Offer offer = persistOffer("Java developer");
        persistSearchProcessOffer(searchProcessId, offer.getId(), firstConfigurationId, SCORE);
        persistSearchProcessOffer(searchProcessId, offer.getId(), secondConfigurationId, SCORE);
        entityManager.clear();

        assertThat(searchProcessOfferRepository.findEvaluatedOfferId(searchProcessId, offer.getPublicId()))
                .contains(offer.getId());
    }

    @Test
    void findEvaluatedOfferId_offerWithoutEvaluations_returnsEmpty() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(entityManager, owner, "Backend jobs");
        Offer offer = persistOffer("Java developer");
        entityManager.clear();

        assertThat(searchProcessOfferRepository.findEvaluatedOfferId(searchProcessId, offer.getPublicId()))
                .isEmpty();
    }

    @Test
    void findEvaluatedOfferId_offerEvaluatedOnlyInOtherProcess_returnsEmpty() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(entityManager, owner, "Backend jobs");
        Long otherSearchProcessId = persistSearchProcess(entityManager, owner, "Frontend jobs");
        Long otherConfigurationId = persistConfiguration(otherSearchProcessId);
        Offer offer = persistOffer("Java developer");
        persistSearchProcessOffer(otherSearchProcessId, offer.getId(), otherConfigurationId, SCORE);
        entityManager.clear();

        assertThat(searchProcessOfferRepository.findEvaluatedOfferId(searchProcessId, offer.getPublicId()))
                .isEmpty();
    }

    // markAsRead

    @Test
    void markAsRead_loadedEvaluation_persistsReadState() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(entityManager, owner, "Backend jobs");
        Long configurationId = persistConfiguration(searchProcessId);
        Offer offer = persistOffer("Java developer");
        SearchProcessOffer persisted = persistSearchProcessOffer(searchProcessId, offer.getId(), configurationId,
                SCORE);
        entityManager.clear();
        SearchProcessOffer loaded = searchProcessOfferRepository
                .findAllBySearchProcessIdAndOfferPublicIdOrderByCreatedAtDesc(searchProcessId, offer.getPublicId())
                .getFirst().searchProcessOffer();

        loaded.markAsRead();
        entityManager.flush();
        entityManager.clear();

        assertThat(searchProcessOfferRepository.findById(persisted.getId()).orElseThrow().isUnread()).isFalse();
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

    private Offer persistOffer(String title) {
        return entityManager.persistAndFlush(new Offer(title, "Description",
                "https://jobs.example.com/" + UUID.randomUUID(),
                "Java, Spring Boot", "3-5 years", "Madrid", WorkMode.REMOTE, "LinkedIn", "Acme",
                Instant.parse("2025-12-01T00:00:00Z")));
    }

    private static Sort sort(Field field, Sort.Direction direction) {
        return new OfferSort(field, direction).toSort();
    }

    private SearchProcessOffer persistSearchProcessOffer(Long searchProcessId, Long offerId, Long configurationId,
                                                         BigDecimal score) {
        return entityManager.persistAndFlush(new SearchProcessOffer(searchProcessId, offerId, configurationId, score));
    }

    // Four offers, newest first: Newest and Third are favourite, Second and Oldest are not.
    private Long persistProcessWithAlternatingFavourites() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(entityManager, owner, "Backend jobs");
        Long configurationId = persistConfiguration(searchProcessId);
        Offer newest = persistOffer("Newest");
        Offer second = persistOffer("Second");
        Offer third = persistOffer("Third");
        Offer oldest = persistOffer("Oldest");
        setCreatedAt(persistSearchProcessOffer(searchProcessId, newest.getId(), configurationId, SCORE),
                Instant.parse("2026-01-04T00:00:00Z"));
        setCreatedAt(persistSearchProcessOffer(searchProcessId, second.getId(), configurationId, SCORE),
                Instant.parse("2026-01-03T00:00:00Z"));
        setCreatedAt(persistSearchProcessOffer(searchProcessId, third.getId(), configurationId, SCORE),
                Instant.parse("2026-01-02T00:00:00Z"));
        setCreatedAt(persistSearchProcessOffer(searchProcessId, oldest.getId(), configurationId, SCORE),
                Instant.parse("2026-01-01T00:00:00Z"));
        persistFavourite(searchProcessId, newest.getId());
        persistFavourite(searchProcessId, third.getId());
        entityManager.clear();
        return searchProcessId;
    }

    private void persistFavourite(Long searchProcessId, Long offerId) {
        entityManager.persistAndFlush(new FavouriteOffer(searchProcessId, offerId));
    }

    // SqlFixtures.setCreatedAt filters by id; search_process_offer has a composite primary key instead.
    private void setCreatedAt(SearchProcessOffer searchProcessOffer, Instant createdAt) {
        updateByCompositeId(searchProcessOffer, "created_at = :value", createdAt);
    }

    private void markAsRead(SearchProcessOffer searchProcessOffer) {
        updateByCompositeId(searchProcessOffer, "is_unread = :value", false);
    }

    private void updateByCompositeId(SearchProcessOffer searchProcessOffer, String assignment, Object value) {
        entityManager.getEntityManager()
                .createNativeQuery("update search_process_offer set " + assignment
                        + " where search_process_id = :searchProcessId and offer_id = :offerId"
                        + " and configuration_id = :configurationId")
                .setParameter("value", value)
                .setParameter("searchProcessId", searchProcessOffer.getId().getSearchProcessId())
                .setParameter("offerId", searchProcessOffer.getId().getOfferId())
                .setParameter("configurationId", searchProcessOffer.getId().getConfigurationId())
                .executeUpdate();
    }
}
