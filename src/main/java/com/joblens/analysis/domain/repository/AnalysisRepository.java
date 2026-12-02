package com.joblens.analysis.domain.repository;

import com.joblens.analysis.domain.entity.Analysis;
import com.joblens.analysis.domain.entity.AnalysisId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface AnalysisRepository extends JpaRepository<Analysis, AnalysisId> {

    /**
     * Returns the analyses of an offer in a search process, newest first; ties are broken by the higher
     * configuration id and then the higher CV id.
     */
    @Query("""
            select a from Analysis a
            where a.id.searchProcessId = :searchProcessId
              and a.id.offerId = :offerId
            order by a.createdAt desc, a.id.configurationId desc, a.id.cvId desc
            """)
    List<Analysis> findAllBySearchProcessIdAndOfferIdOrderByCreatedAtDesc(
            @Param("searchProcessId") Long searchProcessId, @Param("offerId") Long offerId);

    @Modifying(flushAutomatically = true)
    @Query("delete from Analysis a where a.id.searchProcessId in :searchProcessIds")
    void deleteAllBySearchProcessIds(@Param("searchProcessIds") Collection<Long> searchProcessIds);

    @Modifying(flushAutomatically = true)
    @Query("delete from Analysis a where a.id.offerId in :offerIds")
    void deleteAllByOfferIds(@Param("offerIds") Collection<Long> offerIds);
}
