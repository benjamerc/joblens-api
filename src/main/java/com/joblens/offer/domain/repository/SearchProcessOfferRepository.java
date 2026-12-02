package com.joblens.offer.domain.repository;

import com.joblens.offer.domain.entity.SearchProcessOffer;
import com.joblens.offer.domain.entity.SearchProcessOfferId;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SearchProcessOfferRepository extends JpaRepository<SearchProcessOffer, SearchProcessOfferId> {

    /**
     * Returns a page of the {@link SearchProcessOfferRow}s of a search process in the given order. Each row
     * contains an offer with its latest evaluation and whether it is favourite in the process.
     * <p>
     * An offer can have several evaluations in the same process (one per configuration).
     * The {@code not exists} subquery keeps only the latest one for each offer; if two share
     * the same {@code createdAt}, the one with the higher configuration id wins.
     *
     * @param searchProcessId the search process whose offers are listed
     * @param favourite       filters by the favourite mark: {@code null} returns every offer,
     *                        {@code true} only favourite ones and {@code false} only non-favourite ones
     * @param pageable        the page to return and the order of the rows; its sort properties use
     *                        the query aliases {@code spo} (evaluation) and {@code o} (offer)
     * @return one row per offer, ordered by the sort of {@code pageable}; the page total is derived
     *         by Spring Data from the same query
     */
    @Query("""
            select new com.joblens.offer.domain.repository.SearchProcessOfferRow(o, spo,
                case when exists (
                    select 1 from FavouriteOffer f
                    where f.id.searchProcessId = spo.id.searchProcessId
                      and f.id.offerId = spo.id.offerId) then true else false end)
            from SearchProcessOffer spo
            join Offer o on o.id = spo.id.offerId
            where spo.id.searchProcessId = :searchProcessId
              and (:favourite is null
                   or (case when exists (
                           select 1 from FavouriteOffer f
                           where f.id.searchProcessId = spo.id.searchProcessId
                             and f.id.offerId = spo.id.offerId) then true else false end) = :favourite)
              and not exists (
                  select 1 from SearchProcessOffer newer
                  where newer.id.searchProcessId = spo.id.searchProcessId
                    and newer.id.offerId = spo.id.offerId
                    and (newer.createdAt > spo.createdAt
                         or (newer.createdAt = spo.createdAt
                             and newer.id.configurationId > spo.id.configurationId)))
            """)
    Page<SearchProcessOfferRow> findLatestBySearchProcessId(@Param("searchProcessId") Long searchProcessId,
                                                            @Param("favourite") Boolean favourite,
                                                            Pageable pageable);

    /**
     * Returns every evaluation of an offer in a search process (one per configuration), newest first;
     * if two share the same {@code createdAt}, the one with the higher configuration id comes first.
     * <p>
     * All the returned rows share the same offer and the same {@code favourite} value, since the
     * favourite mark belongs to the offer within the search process (a {@code FavouriteOffer} keyed
     * by search process id and offer id), not to each evaluation. Only the evaluation varies, one per
     * configuration of the search process, when it has several.
     */
    @Query("""
            select new com.joblens.offer.domain.repository.SearchProcessOfferRow(o, spo,
                case when exists (
                    select 1 from FavouriteOffer f
                    where f.id.searchProcessId = spo.id.searchProcessId
                      and f.id.offerId = spo.id.offerId) then true else false end)
            from SearchProcessOffer spo
            join Offer o on o.id = spo.id.offerId
            where spo.id.searchProcessId = :searchProcessId
              and o.publicId = :offerPublicId
            order by spo.createdAt desc, spo.id.configurationId desc
            """)
    List<SearchProcessOfferRow> findAllBySearchProcessIdAndOfferPublicIdOrderByCreatedAtDesc(
            @Param("searchProcessId") Long searchProcessId, @Param("offerPublicId") UUID offerPublicId);

    /**
     * Returns the internal id of the offer if the search process has at least one evaluation of it.
     */
    @Query("""
            select distinct o.id
            from SearchProcessOffer spo
            join Offer o on o.id = spo.id.offerId
            where spo.id.searchProcessId = :searchProcessId
              and o.publicId = :offerPublicId
            """)
    Optional<Long> findEvaluatedOfferId(@Param("searchProcessId") Long searchProcessId,
                                        @Param("offerPublicId") UUID offerPublicId);

    @Modifying(flushAutomatically = true)
    @Query("delete from SearchProcessOffer spo where spo.id.searchProcessId in :searchProcessIds")
    void deleteAllBySearchProcessIds(@Param("searchProcessIds") Collection<Long> searchProcessIds);

    @Modifying(flushAutomatically = true)
    @Query("delete from SearchProcessOffer spo where spo.id.offerId in :offerIds")
    void deleteAllByOfferIds(@Param("offerIds") Collection<Long> offerIds);
}
