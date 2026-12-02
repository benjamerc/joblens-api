package com.joblens.offer.domain.repository;

import com.joblens.offer.domain.entity.FavouriteOffer;
import com.joblens.offer.domain.entity.FavouriteOfferId;
import com.joblens.offer.domain.entity.Offer;
import com.joblens.offer.domain.entity.WorkMode;
import com.joblens.support.JpaSliceTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static com.joblens.support.SqlFixtures.countWhere;
import static com.joblens.support.SqlFixtures.persistSearchProcess;
import static com.joblens.support.SqlFixtures.persistUser;
import static org.assertj.core.api.Assertions.assertThat;

@JpaSliceTest
class FavouriteOfferRepositoryTest {

    @Autowired
    private FavouriteOfferRepository favouriteOfferRepository;

    @Autowired
    private TestEntityManager entityManager;

    // save

    @Test
    void save_newFavourite_persistsCompositeKeyAndCreatedAt() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(entityManager, owner, "Backend jobs");
        Long offerId = persistOffer().getId();
        FavouriteOfferId id = new FavouriteOfferId(searchProcessId, offerId);

        favouriteOfferRepository.saveAndFlush(new FavouriteOffer(searchProcessId, offerId));
        entityManager.clear();

        FavouriteOffer loaded = favouriteOfferRepository.findById(id).orElseThrow();
        assertThat(loaded.getId().getSearchProcessId()).isEqualTo(searchProcessId);
        assertThat(loaded.getId().getOfferId()).isEqualTo(offerId);
        assertThat(loaded.getCreatedAt()).isNotNull();
    }

    // existsById

    @Test
    void existsById_favouriteRow_returnsTrue() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(entityManager, owner, "Backend jobs");
        Long offerId = persistOffer().getId();
        entityManager.persistAndFlush(new FavouriteOffer(searchProcessId, offerId));
        entityManager.clear();

        assertThat(favouriteOfferRepository.existsById(new FavouriteOfferId(searchProcessId, offerId))).isTrue();
    }

    @Test
    void existsById_offerFavouriteOnlyInOtherProcess_returnsFalse() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(entityManager, owner, "Backend jobs");
        Long otherSearchProcessId = persistSearchProcess(entityManager, owner, "Backend jobs");
        Long offerId = persistOffer().getId();
        entityManager.persistAndFlush(new FavouriteOffer(otherSearchProcessId, offerId));
        entityManager.clear();

        assertThat(favouriteOfferRepository.existsById(new FavouriteOfferId(searchProcessId, offerId))).isFalse();
    }

    // deleteById

    @Test
    void deleteById_favouriteRow_deletesOnlyThatRow() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(entityManager, owner, "Backend jobs");
        Long offerId = persistOffer().getId();
        Long otherOfferId = persistOffer().getId();
        entityManager.persistAndFlush(new FavouriteOffer(searchProcessId, offerId));
        entityManager.persistAndFlush(new FavouriteOffer(searchProcessId, otherOfferId));
        entityManager.clear();

        favouriteOfferRepository.deleteById(new FavouriteOfferId(searchProcessId, offerId));
        entityManager.flush();
        entityManager.clear();

        assertThat(favouriteOfferRepository.findAll())
                .extracting(favourite -> favourite.getId().getOfferId())
                .containsExactly(otherOfferId);
    }

    // Spring Data ignores a missing id, which keeps DELETE /favourite idempotent.
    @Test
    void deleteById_missingRow_leavesOtherRowsUntouched() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(entityManager, owner, "Backend jobs");
        Long offerId = persistOffer().getId();
        Long otherOfferId = persistOffer().getId();
        entityManager.persistAndFlush(new FavouriteOffer(searchProcessId, otherOfferId));
        entityManager.clear();

        favouriteOfferRepository.deleteById(new FavouriteOfferId(searchProcessId, offerId));
        entityManager.flush();
        entityManager.clear();

        assertThat(favouriteOfferRepository.findAll())
                .extracting(favourite -> favourite.getId().getOfferId())
                .containsExactly(otherOfferId);
    }

    // deleteAllBySearchProcessIds

    @Test
    void deleteAllBySearchProcessIds_oneProcess_deletesOnlyThatProcessFavourites() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(entityManager, owner, "Backend jobs");
        Long otherSearchProcessId = persistSearchProcess(entityManager, owner, "Frontend jobs");
        Long offerId = persistOffer().getId();
        Long otherOfferId = persistOffer().getId();
        entityManager.persistAndFlush(new FavouriteOffer(searchProcessId, offerId));
        entityManager.persistAndFlush(new FavouriteOffer(searchProcessId, otherOfferId));
        entityManager.persistAndFlush(new FavouriteOffer(otherSearchProcessId, offerId));

        favouriteOfferRepository.deleteAllBySearchProcessIds(List.of(searchProcessId));

        assertThat(countFavouritesInDatabase(searchProcessId)).isZero();
        assertThat(countFavouritesInDatabase(otherSearchProcessId)).isEqualTo(1);
    }

    @Test
    void deleteAllBySearchProcessIds_favouritesOfSeveralProcesses_deletesOnlyThoseProcessesFavourites() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long backendProcess = persistSearchProcess(entityManager, owner, "Backend jobs");
        Long frontendProcess = persistSearchProcess(entityManager, owner, "Frontend jobs");
        Long otherProcess = persistSearchProcess(entityManager, owner, "Data jobs");
        Long offerId = persistOffer().getId();
        Long otherOfferId = persistOffer().getId();
        entityManager.persistAndFlush(new FavouriteOffer(backendProcess, offerId));
        entityManager.persistAndFlush(new FavouriteOffer(backendProcess, otherOfferId));
        entityManager.persistAndFlush(new FavouriteOffer(frontendProcess, offerId));
        entityManager.persistAndFlush(new FavouriteOffer(otherProcess, offerId));

        favouriteOfferRepository.deleteAllBySearchProcessIds(List.of(backendProcess, frontendProcess));

        assertThat(countFavouritesInDatabase(backendProcess)).isZero();
        assertThat(countFavouritesInDatabase(frontendProcess)).isZero();
        assertThat(countFavouritesInDatabase(otherProcess)).isEqualTo(1);
    }

    @Test
    void deleteAllBySearchProcessIds_favouriteOffers_keepsOffers() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long searchProcessId = persistSearchProcess(entityManager, owner, "Backend jobs");
        Long offerId = persistOffer().getId();
        Long otherOfferId = persistOffer().getId();
        entityManager.persistAndFlush(new FavouriteOffer(searchProcessId, offerId));
        entityManager.persistAndFlush(new FavouriteOffer(searchProcessId, otherOfferId));

        favouriteOfferRepository.deleteAllBySearchProcessIds(List.of(searchProcessId));

        assertThat(countWhere(entityManager, "offer", "id", offerId)).isEqualTo(1);
        assertThat(countWhere(entityManager, "offer", "id", otherOfferId)).isEqualTo(1);
    }

    // deleteAllByOfferIds

    @Test
    void deleteAllByOfferIds_favouritesOfSeveralOffersAndProcesses_deletesThoseOffersFavouritesInEveryProcess() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long backendProcess = persistSearchProcess(entityManager, owner, "Backend jobs");
        Long frontendProcess = persistSearchProcess(entityManager, owner, "Frontend jobs");
        Long offerId = persistOffer().getId();
        Long otherOfferId = persistOffer().getId();
        Long keptOfferId = persistOffer().getId();
        entityManager.persistAndFlush(new FavouriteOffer(backendProcess, offerId));
        entityManager.persistAndFlush(new FavouriteOffer(frontendProcess, offerId));
        entityManager.persistAndFlush(new FavouriteOffer(backendProcess, otherOfferId));
        entityManager.persistAndFlush(new FavouriteOffer(backendProcess, keptOfferId));
        entityManager.persistAndFlush(new FavouriteOffer(frontendProcess, keptOfferId));

        favouriteOfferRepository.deleteAllByOfferIds(List.of(offerId, otherOfferId));

        assertThat(countWhere(entityManager, "favourite_offer", "offer_id", offerId)).isZero();
        assertThat(countWhere(entityManager, "favourite_offer", "offer_id", otherOfferId)).isZero();
        assertThat(countWhere(entityManager, "favourite_offer", "offer_id", keptOfferId)).isEqualTo(2);
    }

    private long countFavouritesInDatabase(Long searchProcessId) {
        return countWhere(entityManager, "favourite_offer", "search_process_id", searchProcessId);
    }

    private Offer persistOffer() {
        return entityManager.persistAndFlush(new Offer("Java developer", "Description",
                "https://jobs.example.com/" + UUID.randomUUID(),
                "Java, Spring Boot", "3-5 years", "Madrid", WorkMode.REMOTE, "LinkedIn", "Acme",
                Instant.parse("2025-12-01T00:00:00Z")));
    }
}
