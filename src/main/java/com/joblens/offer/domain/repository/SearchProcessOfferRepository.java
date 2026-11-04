package com.joblens.offer.domain.repository;

import com.joblens.offer.domain.entity.SearchProcessOffer;
import com.joblens.offer.domain.entity.SearchProcessOfferId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface SearchProcessOfferRepository extends JpaRepository<SearchProcessOffer, SearchProcessOfferId> {

    /**
     * Returns the offers of a search process, newest first.
     * <p>
     * An offer can have several evaluations in the same process (one per configuration).
     * The {@code not exists} subquery keeps only the latest one for each offer; if two share
     * the same {@code createdAt}, the one with the higher configuration id wins.
     */
    @Query("""
            select new com.joblens.offer.domain.repository.SearchProcessOfferRow(o, spo)
            from SearchProcessOffer spo
            join Offer o on o.id = spo.id.offerId
            where spo.id.searchProcessId = :searchProcessId
              and not exists (
                  select 1 from SearchProcessOffer newer
                  where newer.id.searchProcessId = spo.id.searchProcessId
                    and newer.id.offerId = spo.id.offerId
                    and (newer.createdAt > spo.createdAt
                         or (newer.createdAt = spo.createdAt
                             and newer.id.configurationId > spo.id.configurationId)))
            order by spo.createdAt desc, o.id desc
            """)
    List<SearchProcessOfferRow> findLatestBySearchProcessIdOrderByCreatedAtDesc(
            @Param("searchProcessId") Long searchProcessId);

    /**
     * Returns every evaluation of an offer in a search process (one per configuration), newest first;
     * if two share the same {@code createdAt}, the one with the higher configuration id comes first.
     */
    @Query("""
            select new com.joblens.offer.domain.repository.SearchProcessOfferRow(o, spo)
            from SearchProcessOffer spo
            join Offer o on o.id = spo.id.offerId
            where spo.id.searchProcessId = :searchProcessId
              and o.publicId = :offerPublicId
            order by spo.createdAt desc, spo.id.configurationId desc
            """)
    List<SearchProcessOfferRow> findAllBySearchProcessIdAndOfferPublicIdOrderByCreatedAtDesc(
            @Param("searchProcessId") Long searchProcessId, @Param("offerPublicId") UUID offerPublicId);
}
