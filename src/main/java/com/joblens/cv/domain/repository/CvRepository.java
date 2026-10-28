package com.joblens.cv.domain.repository;

import com.joblens.cv.domain.entity.Cv;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CvRepository extends JpaRepository<Cv, Long> {

    long countByUserId(Long userId);

    List<Cv> findByUserIdOrderByCreatedAtDesc(Long userId);

    @Query("select c.storageKey from Cv c where c.userId = :userId")
    List<String> findStorageKeysByUserId(@Param("userId") Long userId);

    Optional<Cv> findByPublicIdAndUserId(UUID publicId, Long userId);

    @Query("select c.id from Cv c where c.publicId = :publicId and c.userId = :userId")
    Optional<Long> findIdByPublicIdAndUserId(@Param("publicId") UUID publicId, @Param("userId") Long userId);

    @Query("select c.publicId from Cv c where c.id = :id")
    Optional<UUID> findPublicIdById(@Param("id") Long id);

    @Modifying(flushAutomatically = true)
    @Query("delete from Cv c where c.userId = :userId")
    void deleteAllByUserId(@Param("userId") Long userId);
}
