package com.joblens.searchprocess.domain.repository;

import com.joblens.searchprocess.domain.entity.SearchProcess;
import com.joblens.searchprocess.domain.entity.SearchProcessStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SearchProcessRepository extends JpaRepository<SearchProcess, Long> {

    Optional<SearchProcess> findByPublicIdAndUserId(UUID publicId, Long userId);

    @Query("select sp.id from SearchProcess sp where sp.publicId = :publicId and sp.userId = :userId")
    Optional<Long> findIdByPublicIdAndUserId(@Param("publicId") UUID publicId, @Param("userId") Long userId);

    @Query("select sp.id from SearchProcess sp where sp.userId = :userId")
    List<Long> findIdsByUserId(@Param("userId") Long userId);

    @Query("select sp.id from SearchProcess sp where sp.status = :status order by sp.id")
    List<Long> findIdsByStatusOrderById(@Param("status") SearchProcessStatus status);

    List<SearchProcess> findByUserIdOrderByCreatedAtDesc(Long userId);

    long countByUserId(Long userId);

    /**
     * Takes a PostgreSQL transaction-level advisory lock keyed by the user id, so concurrent calls for the same user
     * wait until the holder's transaction commits or rolls back. Must run inside a transaction.
     */
    @Query(value = "select pg_advisory_xact_lock(:userId)", nativeQuery = true)
    void lockByUserId(@Param("userId") Long userId);

    @Modifying(flushAutomatically = true)
    @Query("update SearchProcess sp set sp.currentConfigurationId = null where sp.userId = :userId")
    void clearCurrentConfigurationByUserId(@Param("userId") Long userId);

    @Modifying(flushAutomatically = true)
    @Query("delete from SearchProcess sp where sp.userId = :userId")
    void deleteAllByUserId(@Param("userId") Long userId);
}
