package com.joblens.analysis.web.controller;

import com.joblens.analysis.domain.service.AnalysisService;
import com.joblens.analysis.web.dto.response.AnalysisResponse;
import com.joblens.authentication.api.AuthenticatedUser;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/search-processes/{searchProcessPublicId}/offers/{offerPublicId}/analyses")
@RequiredArgsConstructor
public class AnalysisController {

    private final AnalysisService analysisService;

    @GetMapping
    public ResponseEntity<List<AnalysisResponse>> list(@AuthenticationPrincipal AuthenticatedUser authenticatedUser,
                                                       @PathVariable UUID searchProcessPublicId,
                                                       @PathVariable UUID offerPublicId) {
        return ResponseEntity.ok(analysisService.list(authenticatedUser, searchProcessPublicId, offerPublicId));
    }

    @PostMapping
    public ResponseEntity<AnalysisResponse> generate(@AuthenticationPrincipal AuthenticatedUser authenticatedUser,
                                                     @PathVariable UUID searchProcessPublicId,
                                                     @PathVariable UUID offerPublicId) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(analysisService.generate(authenticatedUser, searchProcessPublicId, offerPublicId));
    }
}
