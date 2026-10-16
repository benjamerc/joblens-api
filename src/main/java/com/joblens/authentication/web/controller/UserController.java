package com.joblens.authentication.web.controller;

import com.joblens.authentication.api.AuthenticatedUser;
import com.joblens.authentication.domain.entity.User;
import com.joblens.authentication.domain.service.UserService;
import com.joblens.authentication.web.dto.request.ChangePasswordRequest;
import com.joblens.authentication.web.dto.request.DeleteAccountRequest;
import com.joblens.authentication.web.dto.response.UserResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    @GetMapping("/me")
    public ResponseEntity<UserResponse> getAccount(@AuthenticationPrincipal AuthenticatedUser authenticatedUser) {
        return ResponseEntity.ok(toResponse(userService.getAccount(authenticatedUser)));
    }

    @PutMapping("/me/password")
    public ResponseEntity<Void> changePassword(@AuthenticationPrincipal AuthenticatedUser authenticatedUser,
                                               @Valid @RequestBody ChangePasswordRequest request) {
        userService.changePassword(authenticatedUser, request.currentPassword(), request.newPassword());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/me")
    public ResponseEntity<Void> deleteAccount(@AuthenticationPrincipal AuthenticatedUser authenticatedUser,
                                              @Valid @RequestBody DeleteAccountRequest request) {
        userService.deleteAccount(authenticatedUser, request.password());
        return ResponseEntity.noContent().build();
    }

    private UserResponse toResponse(User user) {
        return new UserResponse(user.getPublicId(), user.getEmail(), user.getCreatedAt(), user.getUpdatedAt());
    }
}
