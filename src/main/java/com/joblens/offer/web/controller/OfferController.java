package com.joblens.offer.web.controller;

import com.joblens.authentication.api.AuthenticatedUser;
import com.joblens.infrastructure.web.PageResponse;
import com.joblens.offer.domain.service.OfferService;
import com.joblens.offer.domain.service.OfferSort;
import com.joblens.offer.web.dto.response.OfferDetailResponse;
import com.joblens.offer.web.dto.response.OfferEvaluationResponse;
import com.joblens.offer.web.dto.response.OfferSummaryResponse;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/search-processes/{searchProcessPublicId}/offers")
@RequiredArgsConstructor
public class OfferController {

    private final OfferService offerService;

    @GetMapping
    public ResponseEntity<PageResponse<OfferSummaryResponse>> list(
            @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            @PathVariable UUID searchProcessPublicId,
            @RequestParam(required = false) Boolean favourite,
            @RequestParam(defaultValue = "receivedAt,desc") OfferSort sort,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return ResponseEntity.ok(offerService.list(authenticatedUser, searchProcessPublicId, favourite, sort, page,
                size));
    }

    @GetMapping("/{offerPublicId}")
    public ResponseEntity<OfferDetailResponse> get(@AuthenticationPrincipal AuthenticatedUser authenticatedUser,
                                                   @PathVariable UUID searchProcessPublicId,
                                                   @PathVariable UUID offerPublicId) {
        return ResponseEntity.ok(offerService.get(authenticatedUser, searchProcessPublicId, offerPublicId));
    }

    @PostMapping("/{offerPublicId}/evaluations")
    public ResponseEntity<OfferEvaluationResponse> evaluate(
            @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            @PathVariable UUID searchProcessPublicId,
            @PathVariable UUID offerPublicId) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(offerService.evaluate(authenticatedUser, searchProcessPublicId, offerPublicId));
    }
}
