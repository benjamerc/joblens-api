package com.joblens.offer.domain.repository;

import com.joblens.offer.domain.entity.Offer;
import com.joblens.offer.domain.entity.WorkMode;
import com.joblens.support.JpaSliceTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;

import java.time.Instant;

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

    private Offer persistOffer(String url) {
        return entityManager.persistAndFlush(new Offer("Java developer", "Description", url,
                "Java, Spring Boot", "3-5 years", "Madrid", WorkMode.REMOTE, "LinkedIn", "Acme",
                Instant.parse("2025-12-01T00:00:00Z")));
    }
}
