package com.joblens.offer.domain.repository;

import com.joblens.offer.domain.entity.Offer;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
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

    /**
     * Returns the ids of up to {@code limit} offers stored in the database before the cutoff (by {@code createdAt},
     * not the publication date) that have no evaluation received on or after it, lowest ids first. An old offer that
     * an ingestion has just linked to a process is kept, with the user's new evaluation, favourite or analysis.
     */
    @Query("""
            select o.id from Offer o
            where o.createdAt < :cutoff
              and not exists (
                  select 1 from SearchProcessOffer spo
                  where spo.id.offerId = o.id
                    and spo.createdAt >= :cutoff)
            order by o.id
            """)
    List<Long> findIdsCreatedBeforeWithoutEvaluationsSince(@Param("cutoff") Instant cutoff, Limit limit);

    @Modifying(flushAutomatically = true)
    @Query("delete from Offer o where o.id in :offerIds")
    void deleteAllByIds(@Param("offerIds") Collection<Long> offerIds);
}
