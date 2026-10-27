package com.joblens.searchprocess.domain.repository;

import com.joblens.searchprocess.domain.entity.SearchProcess;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SearchProcessRepository extends JpaRepository<SearchProcess, Long> {

    Optional<SearchProcess> findByPublicIdAndUserId(UUID publicId, Long userId);

    List<SearchProcess> findByUserIdOrderByCreatedAtDesc(Long userId);

    @Modifying(flushAutomatically = true)
    @Query("delete from SearchProcess sp where sp.userId = :userId")
    void deleteAllByUserId(@Param("userId") Long userId);
}
