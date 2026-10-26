package com.joblens.searchprocess.domain.service;

import com.joblens.authentication.api.AuthenticatedUser;
import com.joblens.searchprocess.domain.entity.SearchProcess;
import com.joblens.searchprocess.domain.repository.SearchProcessRepository;
import com.joblens.searchprocess.web.dto.response.SearchProcessResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class SearchProcessService {

    private final SearchProcessRepository searchProcessRepository;

    public SearchProcessResponse create(AuthenticatedUser authenticatedUser, String name, String description) {
        SearchProcess savedSearchProcess = searchProcessRepository.save(
                new SearchProcess(authenticatedUser.id(), name.trim(), normalizeDescription(description)));
        return toResponse(savedSearchProcess);
    }

    public List<SearchProcessResponse> list(AuthenticatedUser authenticatedUser) {
        return searchProcessRepository.findByUserIdOrderByCreatedAtDesc(authenticatedUser.id()).stream()
                .map(this::toResponse)
                .toList();
    }

    private String normalizeDescription(String description) {
        if (description == null) {
            return null;
        }
        String trimmed = description.trim();
        return trimmed.isEmpty() ? null : trimmed;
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
