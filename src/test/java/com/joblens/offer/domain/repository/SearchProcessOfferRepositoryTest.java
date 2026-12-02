package com.joblens.offer.domain.repository;

import com.joblens.offer.domain.entity.FavouriteOffer;
import com.joblens.offer.domain.entity.Offer;
import com.joblens.offer.domain.entity.SearchProcessOffer;
import com.joblens.offer.domain.entity.WorkMode;
import com.joblens.offer.domain.service.OfferSort;
import com.joblens.offer.domain.service.OfferSort.Field;
import com.joblens.support.JpaSliceTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.math.BigDecimal;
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
import static org.assertj.core.api.Assertions.tuple;
import static org.springframework.data.domain.Sort.Direction.ASC;
import static org.springframework.data.domain.Sort.Direction.DESC;

@JpaSliceTest
class SearchProcessOfferRepositoryTest {

    private static final BigDecimal SCORE = new BigDecimal("75.00");
    private static final Instant PUBLICATION_DATE = Instant.parse("2025-12-01T00:00:00Z");
    private static final Sort DEFAULT_SORT = sort(Field.RECEIVED_AT, DESC);
    private static final Pageable ALL_ROWS = allRows(DEFAULT_SORT);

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

        assertThat(searchProcessOfferRepository.findLatestBySearchProcessId(searchProcessId, null, ALL_ROWS))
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

        assertThat(searchProcessOfferRepository.findLatestBySearchProcessId(searchProcessId, null, ALL_ROWS))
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

        assertThat(searchProcessOfferRepository.findLatestBySearchProcessId(searchProcessId, null, ALL_ROWS))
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
                searchProcessOfferRepository.findLatestBySearchProcessId(searchProcessId, null, ALL_ROWS).getContent();

        assertThat(rows).hasSize(1);
        SearchProcessOffer row = rows.getFirst().searchProcessOffer();
        assertThat(row.getId().getConfigurationId()).isEqualTo(newerConfigurationId);
        assertThat(row.getScore()).isEqualByComparingTo("90.00");
        assertThat(row.getJustification()).isEqualTo("Justification for 90.00");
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
                searchProcessOfferRepository.findLatestBySearchProcessId(searchProcessId, null, ALL_ROWS).getContent();

        assertThat(rows).hasSize(1);
        SearchProcessOffer row = rows.getFirst().searchProcessOffer();
        assertThat(row.getId().getConfigurationId()).isEqualTo(higherConfigurationId);
        assertThat(row.getScore()).isEqualByComparingTo("90.00");
        assertThat(row.getJustification()).isEqualTo("Justification for 90.00");
    }

    @Test
    void findLatestBySearchProcessId_noOffers_returnsEmptyList() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(entityManager, owner, "Backend jobs");

        assertThat(searchProcessOfferRepository.findLatestBySearchProcessId(searchProcessId, null, ALL_ROWS))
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
                searchProcessOfferRepository.findLatestBySearchProcessId(searchProcessId, null, ALL_ROWS).getContent();

        assertThat(rows).hasSize(1);
        SearchProcessOfferRow row = rows.getFirst();
        assertThat(row.offer().getPublicId()).isEqualTo(offer.getPublicId());
        assertThat(row.offer().getTitle()).isEqualTo("Java developer");
        assertThat(row.searchProcessOffer().getScore()).isEqualByComparingTo("87.50");
        assertThat(row.searchProcessOffer().getJustification()).isEqualTo("Justification for 87.50");
        assertThat(row.searchProcessOffer().isUnread()).isFalse();
    }

    @Test
    void findLatestBySearchProcessId_nullFavouriteFilter_returnsAllOffersNewestFirstWithFavouriteFlag() {
        Long searchProcessId = persistProcessWithAlternatingFavourites();

        assertThat(searchProcessOfferRepository.findLatestBySearchProcessId(searchProcessId, null, ALL_ROWS))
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

        assertThat(searchProcessOfferRepository.findLatestBySearchProcessId(searchProcessId, true, ALL_ROWS))
                .extracting(row -> row.offer().getTitle(), SearchProcessOfferRow::favourite)
                .containsExactly(tuple("Newest", true), tuple("Third", true));
    }

    @Test
    void findLatestBySearchProcessId_falseFavouriteFilter_returnsOnlyNonFavouriteOffersNewestFirst() {
        Long searchProcessId = persistProcessWithAlternatingFavourites();

        assertThat(searchProcessOfferRepository.findLatestBySearchProcessId(searchProcessId, false, ALL_ROWS))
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

        assertThat(searchProcessOfferRepository.findLatestBySearchProcessId(searchProcessId, true, ALL_ROWS))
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

        assertThat(searchProcessOfferRepository.findLatestBySearchProcessId(searchProcessId, false, ALL_ROWS))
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

        assertThat(searchProcessOfferRepository.findLatestBySearchProcessId(searchProcessId, null, ALL_ROWS))
                .extracting(row -> row.offer().getTitle(), SearchProcessOfferRow::favourite)
                .containsExactly(tuple("Java developer", false));
    }

    // findLatestBySearchProcessId: sort

    @Test
    void findLatestBySearchProcessId_publicationDateDesc_returnsNewestPublicationFirst() {
        Long searchProcessId = persistProcessWithDistinctOrders();

        assertThat(titles(searchProcessId, null, sort(Field.PUBLICATION_DATE, DESC)))
                .containsExactly("C", "B", "A", "D");
    }

    @Test
    void findLatestBySearchProcessId_publicationDateAsc_returnsOldestPublicationFirst() {
        Long searchProcessId = persistProcessWithDistinctOrders();

        assertThat(titles(searchProcessId, null, sort(Field.PUBLICATION_DATE, ASC)))
                .containsExactly("D", "A", "B", "C");
    }

    @Test
    void findLatestBySearchProcessId_receivedAtDesc_returnsNewestReceivedFirst() {
        Long searchProcessId = persistProcessWithDistinctOrders();

        assertThat(titles(searchProcessId, null, sort(Field.RECEIVED_AT, DESC)))
                .containsExactly("B", "D", "A", "C");
    }

    @Test
    void findLatestBySearchProcessId_receivedAtAsc_returnsOldestReceivedFirst() {
        Long searchProcessId = persistProcessWithDistinctOrders();

        assertThat(titles(searchProcessId, null, sort(Field.RECEIVED_AT, ASC)))
                .containsExactly("C", "A", "D", "B");
    }

    @Test
    void findLatestBySearchProcessId_scoreDesc_returnsHighestScoreFirst() {
        Long searchProcessId = persistProcessWithDistinctOrders();

        assertThat(titles(searchProcessId, null, sort(Field.SCORE, DESC)))
                .containsExactly("A", "D", "B", "C");
    }

    @Test
    void findLatestBySearchProcessId_scoreAsc_returnsLowestScoreFirst() {
        Long searchProcessId = persistProcessWithDistinctOrders();

        assertThat(titles(searchProcessId, null, sort(Field.SCORE, ASC)))
                .containsExactly("C", "B", "D", "A");
    }

    @ParameterizedTest
    @CsvSource({
            "RECEIVED_AT, ASC", "RECEIVED_AT, DESC",
            "PUBLICATION_DATE, ASC", "PUBLICATION_DATE, DESC",
            "SCORE, ASC", "SCORE, DESC"})
    void findLatestBySearchProcessId_anySortAndOfferEvaluatedBySeveralConfigurations_returnsOfferOnceWithLatestRow(
            Field field, Sort.Direction direction) {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(entityManager, owner, "Backend jobs");
        Long olderConfigurationId = persistConfiguration(searchProcessId);
        Long newerConfigurationId = persistConfiguration(searchProcessId);
        Offer offer = persistOffer("Java developer");
        persistEvaluation(searchProcessId, offer, newerConfigurationId, new BigDecimal("60.00"),
                Instant.parse("2026-01-02T00:00:00Z"));
        persistEvaluation(searchProcessId, offer, olderConfigurationId, new BigDecimal("90.00"),
                Instant.parse("2026-01-01T00:00:00Z"));
        entityManager.clear();

        assertThat(searchProcessOfferRepository.findLatestBySearchProcessId(searchProcessId, null,
                allRows(sort(field, direction))))
                .extracting(row -> row.searchProcessOffer().getId().getConfigurationId())
                .containsExactly(newerConfigurationId);
    }

    // If the older evaluation's score (95) were used, Java would come first.
    @Test
    void findLatestBySearchProcessId_scoreDescAndOlderEvaluationWithHigherScore_sortsByLatestEvaluationScore() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(entityManager, owner, "Backend jobs");
        Long olderConfigurationId = persistConfiguration(searchProcessId);
        Long newerConfigurationId = persistConfiguration(searchProcessId);
        Offer java = persistOffer("Java developer");
        Offer kotlin = persistOffer("Kotlin developer");
        persistEvaluation(searchProcessId, java, olderConfigurationId, new BigDecimal("95.00"),
                Instant.parse("2026-01-01T00:00:00Z"));
        persistEvaluation(searchProcessId, java, newerConfigurationId, new BigDecimal("50.00"),
                Instant.parse("2026-01-02T00:00:00Z"));
        persistEvaluation(searchProcessId, kotlin, olderConfigurationId, new BigDecimal("70.00"),
                Instant.parse("2026-01-01T00:00:00Z"));
        entityManager.clear();

        assertThat(searchProcessOfferRepository.findLatestBySearchProcessId(searchProcessId, null,
                allRows(sort(Field.SCORE, DESC))))
                .extracting(row -> row.offer().getTitle(), row -> row.searchProcessOffer().getId().getConfigurationId())
                .containsExactly(
                        tuple("Kotlin developer", olderConfigurationId),
                        tuple("Java developer", newerConfigurationId));
    }

    // Java's latest evaluation is the newest one, so sorting by evaluation date would put Java first.
    @Test
    void findLatestBySearchProcessId_publicationDateDescAndOfferEvaluatedBySeveralConfigurations_sortsByOfferPublicationDate() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(entityManager, owner, "Backend jobs");
        Long olderConfigurationId = persistConfiguration(searchProcessId);
        Long newerConfigurationId = persistConfiguration(searchProcessId);
        Offer java = persistOffer("Java developer", Instant.parse("2025-12-01T00:00:00Z"));
        Offer kotlin = persistOffer("Kotlin developer", Instant.parse("2025-12-02T00:00:00Z"));
        persistEvaluation(searchProcessId, java, olderConfigurationId, SCORE, Instant.parse("2026-01-01T00:00:00Z"));
        persistEvaluation(searchProcessId, java, newerConfigurationId, SCORE, Instant.parse("2026-01-04T00:00:00Z"));
        persistEvaluation(searchProcessId, kotlin, olderConfigurationId, SCORE, Instant.parse("2026-01-03T00:00:00Z"));
        entityManager.clear();

        assertThat(searchProcessOfferRepository.findLatestBySearchProcessId(searchProcessId, null,
                allRows(sort(Field.PUBLICATION_DATE, DESC))))
                .extracting(row -> row.offer().getTitle(), row -> row.searchProcessOffer().getId().getConfigurationId())
                .containsExactly(
                        tuple("Kotlin developer", olderConfigurationId),
                        tuple("Java developer", newerConfigurationId));
    }

    // Ties stay newest received first and then highest offer id first, although the score is sorted asc.
    @Test
    void findLatestBySearchProcessId_scoreAscWithEqualScores_breaksTiesByReceivedAtDescThenOfferIdDesc() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(entityManager, owner, "Backend jobs");
        Long configurationId = persistConfiguration(searchProcessId);
        Offer first = persistOffer("First");
        Offer second = persistOffer("Second");
        Offer third = persistOffer("Third");
        Offer lowest = persistOffer("Lowest");
        BigDecimal sameScore = new BigDecimal("70.00");
        persistEvaluation(searchProcessId, first, configurationId, sameScore, Instant.parse("2026-01-03T00:00:00Z"));
        persistEvaluation(searchProcessId, second, configurationId, sameScore, Instant.parse("2026-01-01T00:00:00Z"));
        persistEvaluation(searchProcessId, third, configurationId, sameScore, Instant.parse("2026-01-01T00:00:00Z"));
        persistEvaluation(searchProcessId, lowest, configurationId, new BigDecimal("60.00"),
                Instant.parse("2026-01-02T00:00:00Z"));
        entityManager.clear();

        assertThat(titles(searchProcessId, null, sort(Field.SCORE, ASC)))
                .containsExactly("Lowest", "First", "Third", "Second");
    }

    // Ties stay newest received first and then highest offer id first, although the date is sorted asc.
    @Test
    void findLatestBySearchProcessId_publicationDateAscWithEqualDates_breaksTiesByReceivedAtDescThenOfferIdDesc() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(entityManager, owner, "Backend jobs");
        Long configurationId = persistConfiguration(searchProcessId);
        Instant samePublicationDate = Instant.parse("2025-12-01T00:00:00Z");
        Offer first = persistOffer("First", samePublicationDate);
        Offer second = persistOffer("Second", samePublicationDate);
        Offer third = persistOffer("Third", samePublicationDate);
        Offer earliest = persistOffer("Earliest", Instant.parse("2025-11-01T00:00:00Z"));
        persistEvaluation(searchProcessId, first, configurationId, SCORE, Instant.parse("2026-01-03T00:00:00Z"));
        persistEvaluation(searchProcessId, second, configurationId, SCORE, Instant.parse("2026-01-01T00:00:00Z"));
        persistEvaluation(searchProcessId, third, configurationId, SCORE, Instant.parse("2026-01-01T00:00:00Z"));
        persistEvaluation(searchProcessId, earliest, configurationId, SCORE, Instant.parse("2026-01-02T00:00:00Z"));
        entityManager.clear();

        assertThat(titles(searchProcessId, null, sort(Field.PUBLICATION_DATE, ASC)))
                .containsExactly("Earliest", "First", "Third", "Second");
    }

    // The offer id tie-breaker stays desc, although the received date is sorted asc.
    @Test
    void findLatestBySearchProcessId_receivedAtAscWithEqualReceivedAt_breaksTiesByOfferIdDesc() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(entityManager, owner, "Backend jobs");
        Long configurationId = persistConfiguration(searchProcessId);
        Offer first = persistOffer("First");
        Offer second = persistOffer("Second");
        Offer oldest = persistOffer("Oldest");
        persistEvaluation(searchProcessId, first, configurationId, SCORE, Instant.parse("2026-01-02T00:00:00Z"));
        persistEvaluation(searchProcessId, second, configurationId, SCORE, Instant.parse("2026-01-02T00:00:00Z"));
        persistEvaluation(searchProcessId, oldest, configurationId, SCORE, Instant.parse("2026-01-01T00:00:00Z"));
        entityManager.clear();

        assertThat(titles(searchProcessId, null, sort(Field.RECEIVED_AT, ASC)))
                .containsExactly("Oldest", "Second", "First");
    }

    @Test
    void findLatestBySearchProcessId_scoreDescAndNullFavouriteFilter_returnsAllOffersByHighestScoreWithFavouriteFlag() {
        Long searchProcessId = persistProcessWithDistinctOrders();

        assertThat(searchProcessOfferRepository.findLatestBySearchProcessId(searchProcessId, null,
                allRows(sort(Field.SCORE, DESC))))
                .extracting(row -> row.offer().getTitle(), SearchProcessOfferRow::favourite)
                .containsExactly(tuple("A", true), tuple("D", false), tuple("B", false), tuple("C", true));
    }

    @Test
    void findLatestBySearchProcessId_scoreDescAndTrueFavouriteFilter_returnsOnlyFavouriteOffersByHighestScore() {
        Long searchProcessId = persistProcessWithDistinctOrders();

        assertThat(titles(searchProcessId, true, sort(Field.SCORE, DESC))).containsExactly("A", "C");
    }

    @Test
    void findLatestBySearchProcessId_scoreDescAndFalseFavouriteFilter_returnsOnlyNonFavouriteOffersByHighestScore() {
        Long searchProcessId = persistProcessWithDistinctOrders();

        assertThat(titles(searchProcessId, false, sort(Field.SCORE, DESC))).containsExactly("D", "B");
    }

    @Test
    void findLatestBySearchProcessId_publicationDateAscAndNullFavouriteFilter_returnsAllOffersByOldestPublicationWithFavouriteFlag() {
        Long searchProcessId = persistProcessWithDistinctOrders();

        assertThat(searchProcessOfferRepository.findLatestBySearchProcessId(searchProcessId, null,
                allRows(sort(Field.PUBLICATION_DATE, ASC))))
                .extracting(row -> row.offer().getTitle(), SearchProcessOfferRow::favourite)
                .containsExactly(tuple("D", false), tuple("A", true), tuple("B", false), tuple("C", true));
    }

    @Test
    void findLatestBySearchProcessId_publicationDateAscAndTrueFavouriteFilter_returnsOnlyFavouriteOffersByOldestPublication() {
        Long searchProcessId = persistProcessWithDistinctOrders();

        assertThat(titles(searchProcessId, true, sort(Field.PUBLICATION_DATE, ASC))).containsExactly("A", "C");
    }

    @Test
    void findLatestBySearchProcessId_publicationDateAscAndFalseFavouriteFilter_returnsOnlyNonFavouriteOffersByOldestPublication() {
        Long searchProcessId = persistProcessWithDistinctOrders();

        assertThat(titles(searchProcessId, false, sort(Field.PUBLICATION_DATE, ASC))).containsExactly("D", "B");
    }

    // findLatestBySearchProcessId: pagination
    // Spring Data runs the count query only when a page is full or empty; for a partial page it derives the
    // total from the offset. So the total tests use a full or an empty page, most of them with offset > 0.

    @Test
    void findLatestBySearchProcessId_firstPage_returnsFirstOffersAndTotals() {
        Long searchProcessId = persistProcessWithFiveOffers();

        Page<SearchProcessOfferRow> page =
                searchProcessOfferRepository.findLatestBySearchProcessId(searchProcessId, null, page(0, 2));

        assertThat(page).extracting(row -> row.offer().getTitle()).containsExactly("First", "Second");
        assertThat(page.getTotalElements()).isEqualTo(5);
        assertThat(page.getTotalPages()).isEqualTo(3);
    }

    @Test
    void findLatestBySearchProcessId_secondPage_returnsNextOffersAndTotals() {
        Long searchProcessId = persistProcessWithFiveOffers();

        Page<SearchProcessOfferRow> page =
                searchProcessOfferRepository.findLatestBySearchProcessId(searchProcessId, null, page(1, 2));

        assertThat(page).extracting(row -> row.offer().getTitle()).containsExactly("Third", "Fourth");
        assertThat(page.getTotalElements()).isEqualTo(5);
        assertThat(page.getTotalPages()).isEqualTo(3);
    }

    // A partial page: Spring Data derives the total from the offset, the count query does not run.
    @Test
    void findLatestBySearchProcessId_lastPartialPage_returnsRemainingOfferAndTotals() {
        Long searchProcessId = persistProcessWithFiveOffers();

        Page<SearchProcessOfferRow> page =
                searchProcessOfferRepository.findLatestBySearchProcessId(searchProcessId, null, page(2, 2));

        assertThat(page).extracting(row -> row.offer().getTitle()).containsExactly("Fifth");
        assertThat(page.getTotalElements()).isEqualTo(5);
        assertThat(page.getTotalPages()).isEqualTo(3);
    }

    @Test
    void findLatestBySearchProcessId_pageBeyondEnd_returnsEmptyContentAndRealTotal() {
        Long searchProcessId = persistProcessWithFiveOffers();

        Page<SearchProcessOfferRow> page =
                searchProcessOfferRepository.findLatestBySearchProcessId(searchProcessId, null, page(3, 2));

        assertThat(page.getContent()).isEmpty();
        assertThat(page.getTotalElements()).isEqualTo(5);
        assertThat(page.getTotalPages()).isEqualTo(3);
    }

    // Every offer has the same score and received date, so only the offer id tie-breaker orders them.
    @Test
    void findLatestBySearchProcessId_offersWithSameSortValues_returnsEveryOfferOnceAcrossPages() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(entityManager, owner, "Backend jobs");
        Long configurationId = persistConfiguration(searchProcessId);
        Instant sameReceivedAt = Instant.parse("2026-01-01T00:00:00Z");
        List<Long> offerIds = new ArrayList<>();
        for (String title : List.of("A", "B", "C", "D", "E")) {
            Offer offer = persistOffer(title);
            persistEvaluation(searchProcessId, offer, configurationId, SCORE, sameReceivedAt);
            offerIds.add(offer.getId());
        }
        entityManager.clear();

        List<Long> pagedIds = new ArrayList<>();
        for (int pageNumber = 0; pageNumber < 3; pageNumber++) {
            searchProcessOfferRepository.findLatestBySearchProcessId(searchProcessId, null,
                            PageRequest.of(pageNumber, 2, sort(Field.SCORE, DESC)))
                    .forEach(row -> pagedIds.add(row.offer().getId()));
        }

        assertThat(pagedIds).containsExactlyElementsOf(offerIds.reversed());
    }

    // Counting every evaluation instead of one per offer would give 6.
    @Test
    void findLatestBySearchProcessId_offersEvaluatedBySeveralConfigurations_countsEachOfferOnce() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(entityManager, owner, "Backend jobs");
        Long olderConfigurationId = persistConfiguration(searchProcessId);
        Long newerConfigurationId = persistConfiguration(searchProcessId);
        for (String title : List.of("Java developer", "Kotlin developer", "Spring developer")) {
            Offer offer = persistOffer(title);
            persistEvaluation(searchProcessId, offer, olderConfigurationId, SCORE,
                    Instant.parse("2026-01-01T00:00:00Z"));
            persistEvaluation(searchProcessId, offer, newerConfigurationId, SCORE,
                    Instant.parse("2026-01-02T00:00:00Z"));
        }
        entityManager.clear();

        Page<SearchProcessOfferRow> page =
                searchProcessOfferRepository.findLatestBySearchProcessId(searchProcessId, null, page(1, 1));

        assertThat(page.getContent()).hasSize(1);
        assertThat(page.getTotalElements()).isEqualTo(3);
    }

    // Counting the rows of every process would give 5.
    @Test
    void findLatestBySearchProcessId_rowsOfSeveralProcesses_countsOnlyThatProcessOffers() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(entityManager, owner, "Backend jobs");
        Long otherSearchProcessId = persistSearchProcess(entityManager, owner, "Frontend jobs");
        Long configurationId = persistConfiguration(searchProcessId);
        Long otherConfigurationId = persistConfiguration(otherSearchProcessId);
        Offer java = persistOffer("Java developer");
        Offer kotlin = persistOffer("Kotlin developer");
        Offer react = persistOffer("React developer");
        persistSearchProcessOffer(searchProcessId, java.getId(), configurationId, SCORE);
        persistSearchProcessOffer(searchProcessId, kotlin.getId(), configurationId, SCORE);
        persistSearchProcessOffer(otherSearchProcessId, java.getId(), otherConfigurationId, SCORE);
        persistSearchProcessOffer(otherSearchProcessId, kotlin.getId(), otherConfigurationId, SCORE);
        persistSearchProcessOffer(otherSearchProcessId, react.getId(), otherConfigurationId, SCORE);
        entityManager.clear();

        Page<SearchProcessOfferRow> page =
                searchProcessOfferRepository.findLatestBySearchProcessId(searchProcessId, null, page(1, 1));

        assertThat(page.getContent()).hasSize(1);
        assertThat(page.getTotalElements()).isEqualTo(2);
    }

    // Page 1 of size 1 is full for every filter, so the count query runs. The wrong totals that the fixture
    // tells apart are listed above persistProcessWithFiveOffers.
    @ParameterizedTest
    @CsvSource(nullValues = "null", value = {"null, 5", "true, 3", "false, 2"})
    void findLatestBySearchProcessId_anyFavouriteFilterAndPageWithOffset_countsSameOffersAsReturnedWithoutPaging(
            Boolean favourite, long expectedTotal) {
        Long searchProcessId = persistProcessWithFiveOffers();

        Page<SearchProcessOfferRow> page =
                searchProcessOfferRepository.findLatestBySearchProcessId(searchProcessId, favourite, page(1, 1));

        assertThat(page.getContent()).hasSize(1);
        assertThat(page.getTotalElements())
                .isEqualTo(expectedTotal)
                .isEqualTo(titles(searchProcessId, favourite, DEFAULT_SORT).size());
    }

    @Test
    void findLatestBySearchProcessId_scoreDescAndSeveralPages_keepsOrderAcrossPages() {
        Long searchProcessId = persistProcessWithDistinctOrders();

        assertThat(titles(searchProcessId, PageRequest.of(0, 2, sort(Field.SCORE, DESC)))).containsExactly("A", "D");
        assertThat(titles(searchProcessId, PageRequest.of(1, 2, sort(Field.SCORE, DESC)))).containsExactly("B", "C");
    }

    @Test
    void findLatestBySearchProcessId_publicationDateAscAndSeveralPages_keepsOrderAcrossPages() {
        Long searchProcessId = persistProcessWithDistinctOrders();

        assertThat(titles(searchProcessId, PageRequest.of(0, 2, sort(Field.PUBLICATION_DATE, ASC))))
                .containsExactly("D", "A");
        assertThat(titles(searchProcessId, PageRequest.of(1, 2, sort(Field.PUBLICATION_DATE, ASC))))
                .containsExactly("B", "C");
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

    // The lookup ignores the configuration: an evaluation under a configuration other than the newest one counts.
    @Test
    void findEvaluatedOfferId_offerEvaluatedOnlyUnderOtherConfiguration_returnsOfferId() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(entityManager, owner, "Backend jobs");
        Long oldConfigurationId = persistConfiguration(searchProcessId);
        persistConfiguration(searchProcessId);
        Offer offer = persistOffer("Java developer");
        persistSearchProcessOffer(searchProcessId, offer.getId(), oldConfigurationId, SCORE);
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

    // saveAndFlush

    // The new row gets its created_at from @CreationTimestamp, as when the offer is evaluated again.
    @Test
    void saveAndFlush_newEvaluationOfEvaluatedOffer_becomesUnreadLatestRowOfListing() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(entityManager, owner, "Backend jobs");
        Long olderConfigurationId = persistConfiguration(searchProcessId);
        Long currentConfigurationId = persistConfiguration(searchProcessId);
        Offer offer = persistOffer("Java developer");
        persistEvaluation(searchProcessId, offer, olderConfigurationId, SCORE, Instant.parse("2025-12-01T00:00:00Z"));
        entityManager.clear();

        searchProcessOfferRepository.saveAndFlush(new SearchProcessOffer(searchProcessId, offer.getId(),
                currentConfigurationId, new BigDecimal("90.00"), "Encaja con Java"));
        entityManager.clear();

        assertThat(searchProcessOfferRepository.findLatestBySearchProcessId(searchProcessId, null, ALL_ROWS))
                .extracting(row -> row.searchProcessOffer().getId().getConfigurationId(),
                        row -> row.searchProcessOffer().getScore(), row -> row.searchProcessOffer().isUnread())
                .containsExactly(tuple(currentConfigurationId, new BigDecimal("90.00"), true));
    }

    // clear() leaves the persistence context empty, as in a new request, so the insert reaches the database.
    @Test
    void saveAndFlush_existingKey_throwsDataIntegrityViolationWithUniqueViolationSqlState() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(entityManager, owner, "Backend jobs");
        Long configurationId = persistConfiguration(searchProcessId);
        Offer offer = persistOffer("Java developer");
        persistSearchProcessOffer(searchProcessId, offer.getId(), configurationId, SCORE);
        entityManager.clear();

        assertThatThrownBy(() -> searchProcessOfferRepository.saveAndFlush(new SearchProcessOffer(searchProcessId,
                offer.getId(), configurationId, new BigDecimal("90.00"), "Encaja con Java")))
                .isInstanceOf(DataIntegrityViolationException.class)
                .satisfies(e -> assertThat(sqlStates(e)).contains("23505"));
    }

    // A loaded row is not new, so saving it again (detached, as in a later request) updates it instead of inserting.
    @Test
    void saveAndFlush_detachedLoadedEvaluation_updatesExistingRow() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(entityManager, owner, "Backend jobs");
        Long configurationId = persistConfiguration(searchProcessId);
        Offer offer = persistOffer("Java developer");
        SearchProcessOffer persisted = persistSearchProcessOffer(searchProcessId, offer.getId(), configurationId,
                SCORE);
        entityManager.clear();
        SearchProcessOffer loaded = searchProcessOfferRepository.findById(persisted.getId()).orElseThrow();
        entityManager.clear();
        loaded.markAsRead();

        searchProcessOfferRepository.saveAndFlush(loaded);
        entityManager.clear();

        assertThat(searchProcessOfferRepository.findById(persisted.getId()).orElseThrow().isUnread()).isFalse();
        assertThat(countRowsInDatabase(searchProcessId)).isEqualTo(1);
    }

    // After the insert the instance is not new either, so saving it again updates the row.
    @Test
    void saveAndFlush_detachedSavedEvaluation_updatesExistingRow() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(entityManager, owner, "Backend jobs");
        Long configurationId = persistConfiguration(searchProcessId);
        Offer offer = persistOffer("Java developer");
        SearchProcessOffer saved = searchProcessOfferRepository.saveAndFlush(
                new SearchProcessOffer(searchProcessId, offer.getId(), configurationId, SCORE, "Encaja con Java"));
        entityManager.clear();
        saved.markAsRead();

        searchProcessOfferRepository.saveAndFlush(saved);
        entityManager.clear();

        assertThat(searchProcessOfferRepository.findById(saved.getId()).orElseThrow().isUnread()).isFalse();
        assertThat(countRowsInDatabase(searchProcessId)).isEqualTo(1);
    }

    @Test
    void saveAndFlush_unknownSearchProcess_throwsDataIntegrityViolationWithoutUniqueViolationSqlState() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(entityManager, owner, "Backend jobs");
        Long configurationId = persistConfiguration(searchProcessId);
        Offer offer = persistOffer("Java developer");
        entityManager.clear();
        Long deletedSearchProcessId = searchProcessId + 1000;

        assertThatThrownBy(() -> searchProcessOfferRepository.saveAndFlush(new SearchProcessOffer(
                deletedSearchProcessId, offer.getId(), configurationId, SCORE, "Encaja con Java")))
                .isInstanceOf(DataIntegrityViolationException.class)
                .satisfies(e -> assertThat(sqlStates(e)).contains("23503").doesNotContain("23505"));
    }

    // deleteAllBySearchProcessIds

    @Test
    void deleteAllBySearchProcessIds_oneProcess_deletesOnlyThatProcessRows() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(entityManager, owner, "Backend jobs");
        Long otherSearchProcessId = persistSearchProcess(entityManager, owner, "Frontend jobs");
        Long configurationId = persistConfiguration(searchProcessId);
        Long olderConfigurationId = persistConfiguration(searchProcessId);
        Long otherConfigurationId = persistConfiguration(otherSearchProcessId);
        Offer offer = persistOffer("Java developer");
        persistSearchProcessOffer(searchProcessId, offer.getId(), configurationId, SCORE);
        persistSearchProcessOffer(searchProcessId, offer.getId(), olderConfigurationId, SCORE);
        persistSearchProcessOffer(otherSearchProcessId, offer.getId(), otherConfigurationId, SCORE);

        searchProcessOfferRepository.deleteAllBySearchProcessIds(List.of(searchProcessId));

        assertThat(countRowsInDatabase(searchProcessId)).isZero();
        assertThat(countRowsInDatabase(otherSearchProcessId)).isEqualTo(1);
    }

    @Test
    void deleteAllBySearchProcessIds_rowsOfSeveralProcesses_deletesOnlyThoseProcessesRows() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long backendProcess = persistSearchProcess(entityManager, owner, "Backend jobs");
        Long frontendProcess = persistSearchProcess(entityManager, owner, "Frontend jobs");
        Long otherProcess = persistSearchProcess(entityManager, owner, "Data jobs");
        Long backendConfigurationId = persistConfiguration(backendProcess);
        Long frontendConfigurationId = persistConfiguration(frontendProcess);
        Long otherConfigurationId = persistConfiguration(otherProcess);
        Offer javaOffer = persistOffer("Java developer");
        Offer reactOffer = persistOffer("React developer");
        persistSearchProcessOffer(backendProcess, javaOffer.getId(), backendConfigurationId, SCORE);
        persistSearchProcessOffer(backendProcess, reactOffer.getId(), backendConfigurationId, SCORE);
        persistSearchProcessOffer(frontendProcess, reactOffer.getId(), frontendConfigurationId, SCORE);
        persistSearchProcessOffer(otherProcess, javaOffer.getId(), otherConfigurationId, SCORE);

        searchProcessOfferRepository.deleteAllBySearchProcessIds(List.of(backendProcess, frontendProcess));

        assertThat(countRowsInDatabase(backendProcess)).isZero();
        assertThat(countRowsInDatabase(frontendProcess)).isZero();
        assertThat(countRowsInDatabase(otherProcess)).isEqualTo(1);
    }

    @Test
    void deleteAllBySearchProcessIds_evaluatedOffers_keepsOffers() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(entityManager, owner, "Backend jobs");
        Long configurationId = persistConfiguration(searchProcessId);
        Offer javaOffer = persistOffer("Java developer");
        Offer reactOffer = persistOffer("React developer");
        persistSearchProcessOffer(searchProcessId, javaOffer.getId(), configurationId, SCORE);
        persistSearchProcessOffer(searchProcessId, reactOffer.getId(), configurationId, SCORE);

        searchProcessOfferRepository.deleteAllBySearchProcessIds(List.of(searchProcessId));

        assertThat(countWhere(entityManager, "offer", "id", javaOffer.getId())).isEqualTo(1);
        assertThat(countWhere(entityManager, "offer", "id", reactOffer.getId())).isEqualTo(1);
    }

    // deleteAllByOfferIds

    @Test
    void deleteAllByOfferIds_rowsOfSeveralOffersAndProcesses_deletesThoseOffersRowsInEveryProcessAndConfiguration() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long backendProcess = persistSearchProcess(entityManager, owner, "Backend jobs");
        Long frontendProcess = persistSearchProcess(entityManager, owner, "Frontend jobs");
        Long backendConfigurationId = persistConfiguration(backendProcess);
        Long olderBackendConfigurationId = persistConfiguration(backendProcess);
        Long frontendConfigurationId = persistConfiguration(frontendProcess);
        Offer javaOffer = persistOffer("Java developer");
        Offer reactOffer = persistOffer("React developer");
        Offer keptOffer = persistOffer("Go developer");
        persistSearchProcessOffer(backendProcess, javaOffer.getId(), backendConfigurationId, SCORE);
        persistSearchProcessOffer(backendProcess, javaOffer.getId(), olderBackendConfigurationId, SCORE);
        persistSearchProcessOffer(frontendProcess, javaOffer.getId(), frontendConfigurationId, SCORE);
        persistSearchProcessOffer(frontendProcess, reactOffer.getId(), frontendConfigurationId, SCORE);
        persistSearchProcessOffer(backendProcess, keptOffer.getId(), backendConfigurationId, SCORE);
        persistSearchProcessOffer(frontendProcess, keptOffer.getId(), frontendConfigurationId, SCORE);

        searchProcessOfferRepository.deleteAllByOfferIds(List.of(javaOffer.getId(), reactOffer.getId()));

        assertThat(countWhere(entityManager, "search_process_offer", "offer_id", javaOffer.getId())).isZero();
        assertThat(countWhere(entityManager, "search_process_offer", "offer_id", reactOffer.getId())).isZero();
        assertThat(countWhere(entityManager, "search_process_offer", "offer_id", keptOffer.getId())).isEqualTo(2);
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
        return countWhere(entityManager, "search_process_offer", "search_process_id", searchProcessId);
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
        return persistOffer(title, PUBLICATION_DATE);
    }

    private Offer persistOffer(String title, Instant publicationDate) {
        return entityManager.persistAndFlush(new Offer(title, "Description",
                "https://jobs.example.com/" + UUID.randomUUID(),
                "Java, Spring Boot", "3-5 years", "Madrid", WorkMode.REMOTE, "LinkedIn", "Acme",
                publicationDate));
    }

    private void persistEvaluation(Long searchProcessId, Offer offer, Long configurationId, BigDecimal score,
                                   Instant receivedAt) {
        setCreatedAt(persistSearchProcessOffer(searchProcessId, offer.getId(), configurationId, score), receivedAt);
    }

    // Four offers inserted in the order A, B, C, D (ascending ids). Received date, publication date and score
    // each give a different order, none of them equal to the id order or its reverse:
    // receivedAt desc B, D, A, C; publicationDate desc C, B, A, D; score desc A, D, B, C.
    // A and C are favourite.
    private Long persistProcessWithDistinctOrders() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(entityManager, owner, "Backend jobs");
        Long configurationId = persistConfiguration(searchProcessId);
        Offer a = persistOffer("A", Instant.parse("2025-12-02T00:00:00Z"));
        Offer b = persistOffer("B", Instant.parse("2025-12-03T00:00:00Z"));
        Offer c = persistOffer("C", Instant.parse("2025-12-04T00:00:00Z"));
        Offer d = persistOffer("D", Instant.parse("2025-12-01T00:00:00Z"));
        persistEvaluation(searchProcessId, a, configurationId, new BigDecimal("90.00"),
                Instant.parse("2026-01-02T00:00:00Z"));
        persistEvaluation(searchProcessId, b, configurationId, new BigDecimal("70.00"),
                Instant.parse("2026-01-04T00:00:00Z"));
        persistEvaluation(searchProcessId, c, configurationId, new BigDecimal("60.00"),
                Instant.parse("2026-01-01T00:00:00Z"));
        persistEvaluation(searchProcessId, d, configurationId, new BigDecimal("80.00"),
                Instant.parse("2026-01-03T00:00:00Z"));
        persistFavourite(searchProcessId, a.getId());
        persistFavourite(searchProcessId, c.getId());
        entityManager.clear();
        return searchProcessId;
    }

    private static Sort sort(Field field, Sort.Direction direction) {
        return new OfferSort(field, direction).toSort();
    }

    // A single page larger than any fixture, for the tests that check content and order, not paging.
    private static Pageable allRows(Sort sort) {
        return PageRequest.of(0, 100, sort);
    }

    private static Pageable page(int page, int size) {
        return PageRequest.of(page, size, DEFAULT_SORT);
    }

    private List<String> titles(Long searchProcessId, Pageable pageable) {
        return searchProcessOfferRepository.findLatestBySearchProcessId(searchProcessId, null, pageable).stream()
                .map(row -> row.offer().getTitle())
                .toList();
    }

    // Five offers, newest received first: First, Second, Third, Fourth, Fifth. First, Third and Fifth are
    // favourite. First and Fourth also have an older evaluation by another configuration, and another process
    // has evaluations of First and Second plus an offer of its own. So a count of every evaluation would give
    // 7 / 4 / 3 (favourite null / true / false) instead of 5 / 3 / 2, and a count of every process 8 instead of 5.
    private Long persistProcessWithFiveOffers() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(entityManager, owner, "Backend jobs");
        Long otherSearchProcessId = persistSearchProcess(entityManager, owner, "Frontend jobs");
        Long configurationId = persistConfiguration(searchProcessId);
        Long olderConfigurationId = persistConfiguration(searchProcessId);
        Long otherConfigurationId = persistConfiguration(otherSearchProcessId);
        Offer first = persistOffer("First");
        Offer second = persistOffer("Second");
        Offer third = persistOffer("Third");
        Offer fourth = persistOffer("Fourth");
        Offer fifth = persistOffer("Fifth");
        Offer otherProcessOnly = persistOffer("Other process only");
        persistEvaluation(searchProcessId, first, configurationId, SCORE, Instant.parse("2026-01-05T00:00:00Z"));
        persistEvaluation(searchProcessId, second, configurationId, SCORE, Instant.parse("2026-01-04T00:00:00Z"));
        persistEvaluation(searchProcessId, third, configurationId, SCORE, Instant.parse("2026-01-03T00:00:00Z"));
        persistEvaluation(searchProcessId, fourth, configurationId, SCORE, Instant.parse("2026-01-02T00:00:00Z"));
        persistEvaluation(searchProcessId, fifth, configurationId, SCORE, Instant.parse("2026-01-01T00:00:00Z"));
        persistEvaluation(searchProcessId, first, olderConfigurationId, SCORE, Instant.parse("2025-12-01T00:00:00Z"));
        persistEvaluation(searchProcessId, fourth, olderConfigurationId, SCORE,
                Instant.parse("2025-12-01T00:00:00Z"));
        persistEvaluation(otherSearchProcessId, first, otherConfigurationId, SCORE,
                Instant.parse("2026-01-06T00:00:00Z"));
        persistEvaluation(otherSearchProcessId, second, otherConfigurationId, SCORE,
                Instant.parse("2026-01-06T00:00:00Z"));
        persistEvaluation(otherSearchProcessId, otherProcessOnly, otherConfigurationId, SCORE,
                Instant.parse("2026-01-06T00:00:00Z"));
        persistFavourite(searchProcessId, first.getId());
        persistFavourite(searchProcessId, third.getId());
        persistFavourite(searchProcessId, fifth.getId());
        entityManager.clear();
        return searchProcessId;
    }

    private List<String> titles(Long searchProcessId, Boolean favourite, Sort sort) {
        return searchProcessOfferRepository.findLatestBySearchProcessId(searchProcessId, favourite, allRows(sort))
                .stream()
                .map(row -> row.offer().getTitle())
                .toList();
    }

    private SearchProcessOffer persistSearchProcessOffer(Long searchProcessId, Long offerId, Long configurationId,
                                                         BigDecimal score) {
        return entityManager.persistAndFlush(
                new SearchProcessOffer(searchProcessId, offerId, configurationId, score, justification(score)));
    }

    // Derived from the score, so each evaluation has its own justification.
    private static String justification(BigDecimal score) {
        return "Justification for " + score;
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
