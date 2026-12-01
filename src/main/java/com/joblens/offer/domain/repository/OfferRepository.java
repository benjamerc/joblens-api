package com.joblens.offer.domain.repository;

import com.joblens.offer.domain.entity.Offer;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface OfferRepository extends JpaRepository<Offer, Long> {

    Optional<Offer> findByUrl(String url);

    @Query("""
            select o from Offer o
            where o.publicId = :offerPublicId
              and exists (
                  select 1 from SearchProcessOffer spo
                  where spo.id.searchProcessId = :searchProcessId
                    and spo.id.offerId = o.id)
            """)
    Optional<Offer> findEvaluatedBySearchProcessIdAndPublicId(@Param("searchProcessId") Long searchProcessId,
                                                              @Param("offerPublicId") UUID offerPublicId);
}
