package com.joblens.authentication.infrastructure.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "app.auth")
public record RefreshTokenProperties(Duration refreshTokenTtl) {
}
