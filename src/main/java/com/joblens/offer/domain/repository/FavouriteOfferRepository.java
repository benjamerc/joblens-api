package com.joblens.offer.domain.repository;

import com.joblens.offer.domain.entity.FavouriteOffer;
import com.joblens.offer.domain.entity.FavouriteOfferId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;

public interface FavouriteOfferRepository extends JpaRepository<FavouriteOffer, FavouriteOfferId> {

    @Modifying(flushAutomatically = true)
    @Query("delete from FavouriteOffer f where f.id.searchProcessId in :searchProcessIds")
    void deleteAllBySearchProcessIds(@Param("searchProcessIds") Collection<Long> searchProcessIds);

    @Modifying(flushAutomatically = true)
    @Query("delete from FavouriteOffer f where f.id.offerId in :offerIds")
    void deleteAllByOfferIds(@Param("offerIds") Collection<Long> offerIds);
}
