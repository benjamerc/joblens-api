package com.joblens.cv.domain.repository;

import com.joblens.cv.domain.entity.Cv;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CvRepository extends JpaRepository<Cv, Long> {

    long countByUserId(Long userId);

    List<Cv> findByUserIdOrderByCreatedAtDesc(Long userId);

    Optional<Cv> findByPublicIdAndUserId(UUID publicId, Long userId);
}
