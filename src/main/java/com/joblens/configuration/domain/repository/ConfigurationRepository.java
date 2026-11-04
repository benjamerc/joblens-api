package com.joblens.configuration.domain.repository;

import com.joblens.configuration.api.ConfigurationReference;
import com.joblens.configuration.domain.entity.Configuration;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ConfigurationRepository extends JpaRepository<Configuration, Long> {

    List<Configuration> findBySearchProcessIdOrderByCreatedAtDesc(Long searchProcessId);

    Optional<Configuration> findByPublicIdAndSearchProcessId(UUID publicId, Long searchProcessId);

    @Query("select c.id from Configuration c where c.publicId = :publicId and c.searchProcessId = :searchProcessId")
    Optional<Long> findIdByPublicIdAndSearchProcessId(@Param("publicId") UUID publicId,
                                                      @Param("searchProcessId") Long searchProcessId);

    @Query("select c.publicId from Configuration c where c.id = :id")
    Optional<UUID> findPublicIdById(@Param("id") Long id);

    @Query("""
            select new com.joblens.configuration.api.ConfigurationReference(c.id, c.publicId, c.name)
            from Configuration c
            where c.id in :ids
            """)
    List<ConfigurationReference> findReferencesByIds(@Param("ids") Collection<Long> ids);

    @Modifying(flushAutomatically = true)
    @Query("delete from Configuration c where c.searchProcessId in :searchProcessIds")
    void deleteAllBySearchProcessIds(@Param("searchProcessIds") Collection<Long> searchProcessIds);
}
