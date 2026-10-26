package com.joblens.searchprocess.domain.service;

import com.joblens.authentication.api.AuthenticatedUser;
import com.joblens.searchprocess.domain.entity.SearchProcess;
import com.joblens.searchprocess.domain.exception.SearchProcessNotFoundException;
import com.joblens.searchprocess.domain.repository.SearchProcessRepository;
import com.joblens.searchprocess.web.dto.response.SearchProcessResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class SearchProcessService {

    private final SearchProcessRepository searchProcessRepository;

    public SearchProcessResponse create(AuthenticatedUser authenticatedUser, String name, String description) {
        SearchProcess savedSearchProcess = searchProcessRepository.save(
                new SearchProcess(authenticatedUser.id(), name.strip(), normalizeDescription(description)));
        return toResponse(savedSearchProcess);
    }

    public List<SearchProcessResponse> list(AuthenticatedUser authenticatedUser) {
        return searchProcessRepository.findByUserIdOrderByCreatedAtDesc(authenticatedUser.id()).stream()
                .map(this::toResponse)
                .toList();
    }

    public SearchProcessResponse get(AuthenticatedUser authenticatedUser, UUID publicId) {
        return toResponse(findOwnedSearchProcess(authenticatedUser, publicId));
    }

    @Transactional
    public SearchProcessResponse pause(AuthenticatedUser authenticatedUser, UUID publicId) {
        SearchProcess searchProcess = findOwnedSearchProcess(authenticatedUser, publicId);
        searchProcess.pause();
        // The response needs the updatedAt that @UpdateTimestamp only generates at flush time.
        searchProcessRepository.flush();
        return toResponse(searchProcess);
    }

    @Transactional
    public SearchProcessResponse resume(AuthenticatedUser authenticatedUser, UUID publicId) {
        SearchProcess searchProcess = findOwnedSearchProcess(authenticatedUser, publicId);
        searchProcess.resume();
        // The response needs the updatedAt that @UpdateTimestamp only generates at flush time.
        searchProcessRepository.flush();
        return toResponse(searchProcess);
    }

    private SearchProcess findOwnedSearchProcess(AuthenticatedUser authenticatedUser, UUID publicId) {
        return searchProcessRepository.findByPublicIdAndUserId(publicId, authenticatedUser.id())
                .orElseThrow(SearchProcessNotFoundException::new);
    }

    private String normalizeDescription(String description) {
        if (description == null || description.isBlank()) {
            return null;
        }
        return description.strip();
    }

    private SearchProcessResponse toResponse(SearchProcess searchProcess) {
        return new SearchProcessResponse(
                searchProcess.getPublicId(),
                searchProcess.getName(),
                searchProcess.getDescription(),
                searchProcess.getStatus(),
                searchProcess.getCreatedAt(),
                searchProcess.getUpdatedAt());
    }
}
