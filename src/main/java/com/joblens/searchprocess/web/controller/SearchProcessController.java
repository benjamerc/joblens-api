package com.joblens.searchprocess.web.controller;

import com.joblens.authentication.api.AuthenticatedUser;
import com.joblens.searchprocess.domain.service.SearchProcessService;
import com.joblens.searchprocess.web.dto.request.CreateSearchProcessRequest;
import com.joblens.searchprocess.web.dto.request.UpdateSearchProcessRequest;
import com.joblens.searchprocess.web.dto.response.SearchProcessResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/search-processes")
@RequiredArgsConstructor
public class SearchProcessController {

    private final SearchProcessService searchProcessService;

    @PostMapping
    public ResponseEntity<SearchProcessResponse> create(@AuthenticationPrincipal AuthenticatedUser authenticatedUser,
                                                        @Valid @RequestBody CreateSearchProcessRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(searchProcessService.create(authenticatedUser, request.name(), request.description()));
    }

    @GetMapping
    public ResponseEntity<List<SearchProcessResponse>> list(@AuthenticationPrincipal AuthenticatedUser authenticatedUser) {
        return ResponseEntity.ok(searchProcessService.list(authenticatedUser));
    }

    @GetMapping("/{publicId}")
    public ResponseEntity<SearchProcessResponse> get(@AuthenticationPrincipal AuthenticatedUser authenticatedUser,
                                                     @PathVariable UUID publicId) {
        return ResponseEntity.ok(searchProcessService.get(authenticatedUser, publicId));
    }

    @PutMapping("/{publicId}")
    public ResponseEntity<SearchProcessResponse> update(@AuthenticationPrincipal AuthenticatedUser authenticatedUser,
                                                        @PathVariable UUID publicId,
                                                        @Valid @RequestBody UpdateSearchProcessRequest request) {
        return ResponseEntity.ok(
                searchProcessService.update(authenticatedUser, publicId, request.name(), request.description()));
    }

    @PostMapping("/{publicId}/pause")
    public ResponseEntity<SearchProcessResponse> pause(@AuthenticationPrincipal AuthenticatedUser authenticatedUser,
                                                       @PathVariable UUID publicId) {
        return ResponseEntity.ok(searchProcessService.pause(authenticatedUser, publicId));
    }

    @PostMapping("/{publicId}/resume")
    public ResponseEntity<SearchProcessResponse> resume(@AuthenticationPrincipal AuthenticatedUser authenticatedUser,
                                                        @PathVariable UUID publicId) {
        return ResponseEntity.ok(searchProcessService.resume(authenticatedUser, publicId));
    }

    @PutMapping("/{publicId}/cv/{cvPublicId}")
    public ResponseEntity<SearchProcessResponse> assignCv(@AuthenticationPrincipal AuthenticatedUser authenticatedUser,
                                                          @PathVariable UUID publicId,
                                                          @PathVariable UUID cvPublicId) {
        return ResponseEntity.ok(searchProcessService.assignCv(authenticatedUser, publicId, cvPublicId));
    }

    @PutMapping("/{publicId}/configuration/{configurationPublicId}")
    public ResponseEntity<SearchProcessResponse> assignConfiguration(
            @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            @PathVariable UUID publicId,
            @PathVariable UUID configurationPublicId) {
        return ResponseEntity.ok(
                searchProcessService.assignConfiguration(authenticatedUser, publicId, configurationPublicId));
    }

    @DeleteMapping("/{publicId}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal AuthenticatedUser authenticatedUser,
                                       @PathVariable UUID publicId) {
        searchProcessService.delete(authenticatedUser, publicId);
        return ResponseEntity.noContent().build();
    }
}
