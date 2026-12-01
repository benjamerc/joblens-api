package com.joblens.analysis.domain.repository;

import com.joblens.analysis.domain.entity.Analysis;
import com.joblens.analysis.domain.entity.AnalysisId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;

public interface AnalysisRepository extends JpaRepository<Analysis, AnalysisId> {

    @Modifying(flushAutomatically = true)
    @Query("delete from Analysis a where a.id.searchProcessId in :searchProcessIds")
    void deleteAllBySearchProcessIds(@Param("searchProcessIds") Collection<Long> searchProcessIds);
}
