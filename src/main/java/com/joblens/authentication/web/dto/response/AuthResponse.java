package com.joblens.authentication.web.dto.response;

public record AuthResponse(
        String accessToken,
        String refreshToken,
        long expiresInSeconds
) {
}
