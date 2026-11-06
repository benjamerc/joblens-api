package com.joblens.offer.web.controller;

import com.joblens.authentication.api.AuthenticatedUser;
import com.joblens.offer.domain.service.FavouriteOfferService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/search-processes/{searchProcessPublicId}/offers/{offerPublicId}/favourite")
@RequiredArgsConstructor
public class FavouriteOfferController {

    private final FavouriteOfferService favouriteOfferService;

    @PutMapping
    public ResponseEntity<Void> add(@AuthenticationPrincipal AuthenticatedUser authenticatedUser,
                                    @PathVariable UUID searchProcessPublicId,
                                    @PathVariable UUID offerPublicId) {
        favouriteOfferService.add(authenticatedUser, searchProcessPublicId, offerPublicId);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping
    public ResponseEntity<Void> remove(@AuthenticationPrincipal AuthenticatedUser authenticatedUser,
                                       @PathVariable UUID searchProcessPublicId,
                                       @PathVariable UUID offerPublicId) {
        favouriteOfferService.remove(authenticatedUser, searchProcessPublicId, offerPublicId);
        return ResponseEntity.noContent().build();
    }
}
