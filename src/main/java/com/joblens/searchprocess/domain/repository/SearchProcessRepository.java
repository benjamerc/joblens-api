package com.joblens.searchprocess.domain.repository;

import com.joblens.searchprocess.domain.entity.SearchProcess;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SearchProcessRepository extends JpaRepository<SearchProcess, Long> {

    Optional<SearchProcess> findByPublicIdAndUserId(UUID publicId, Long userId);

    List<SearchProcess> findByUserIdOrderByCreatedAtDesc(Long userId);
}
