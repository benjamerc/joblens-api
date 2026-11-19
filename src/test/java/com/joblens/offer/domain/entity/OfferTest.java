package com.joblens.offer.domain.entity;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class OfferTest {

    @Test
    void completeNormalization_offerWithoutExperienceAndLocation_setsBoth() {
        Offer offer = new Offer("Desarrollador Java", "Buscamos un desarrollador Java.",
                "https://www.getonbrd.com/jobs/desarrollador-java-sonda-santiago", "Java, Spring Boot", null, null,
                WorkMode.HYBRID, "Get on Board", "SONDA", Instant.parse("2026-11-06T19:29:36Z"));

        offer.completeNormalization("Semi Senior (3+ años)", "Santiago, Chile");

        assertThat(offer.getExperience()).isEqualTo("Semi Senior (3+ años)");
        assertThat(offer.getLocation()).isEqualTo("Santiago, Chile");
    }
}
