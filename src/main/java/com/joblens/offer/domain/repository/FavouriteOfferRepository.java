package com.joblens.offer.domain.repository;

import com.joblens.offer.domain.entity.FavouriteOffer;
import com.joblens.offer.domain.entity.FavouriteOfferId;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FavouriteOfferRepository extends JpaRepository<FavouriteOffer, FavouriteOfferId> {
}
