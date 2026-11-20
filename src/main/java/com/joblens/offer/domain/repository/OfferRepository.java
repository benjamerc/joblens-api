package com.joblens.offer.domain.repository;

import com.joblens.offer.domain.entity.Offer;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface OfferRepository extends JpaRepository<Offer, Long> {

    Optional<Offer> findByUrl(String url);
}
