package com.joblens.configuration.web.controller;

import com.joblens.authentication.api.AuthenticatedUser;
import com.joblens.configuration.domain.service.ConfigurationService;
import com.joblens.configuration.web.dto.request.CreateConfigurationRequest;
import com.joblens.configuration.web.dto.response.ConfigurationResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/search-processes/{searchProcessPublicId}/configurations")
@RequiredArgsConstructor
public class ConfigurationController {

    private final ConfigurationService configurationService;

    @PostMapping
    public ResponseEntity<ConfigurationResponse> create(@AuthenticationPrincipal AuthenticatedUser authenticatedUser,
                                                        @PathVariable UUID searchProcessPublicId,
                                                        @Valid @RequestBody CreateConfigurationRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(configurationService.create(authenticatedUser, searchProcessPublicId, request.name(),
                        request.description(), request.jobPosition(), request.excludedKeywords(),
                        request.technologies(), request.experience(), request.location(), request.workMode()));
    }

    @GetMapping
    public ResponseEntity<List<ConfigurationResponse>> list(
            @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            @PathVariable UUID searchProcessPublicId) {
        return ResponseEntity.ok(configurationService.list(authenticatedUser, searchProcessPublicId));
    }

    @GetMapping("/{configurationPublicId}")
    public ResponseEntity<ConfigurationResponse> get(@AuthenticationPrincipal AuthenticatedUser authenticatedUser,
                                                     @PathVariable UUID searchProcessPublicId,
                                                     @PathVariable UUID configurationPublicId) {
        return ResponseEntity.ok(configurationService.get(authenticatedUser, searchProcessPublicId,
                configurationPublicId));
    }
}
