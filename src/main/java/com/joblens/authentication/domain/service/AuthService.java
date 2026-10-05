package com.joblens.authentication.domain.service;

import com.joblens.authentication.domain.entity.User;
import com.joblens.authentication.domain.exception.EmailAlreadyExistsException;
import com.joblens.authentication.domain.exception.InvalidCredentialsException;
import com.joblens.authentication.domain.repository.UserRepository;
import com.joblens.authentication.infrastructure.security.JwtService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;

    public record AuthTokens(String accessToken, String refreshToken, long expiresInSeconds) {
    }

    @Transactional
    public AuthTokens register(String email, String rawPassword) {
        String normalizedEmail = normalize(email);
        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new EmailAlreadyExistsException();
        }
        try {
            User user = userRepository.saveAndFlush(
                    new User(normalizedEmail, passwordEncoder.encode(rawPassword)));
            return issueTokens(user);
        } catch (DataIntegrityViolationException e) {
            throw new EmailAlreadyExistsException();
        }
    }

    public AuthTokens login(String email, String rawPassword) {
        User user = userRepository.findByEmail(normalize(email))
                .filter(u -> passwordEncoder.matches(rawPassword, u.getPasswordHash()))
                .orElseThrow(InvalidCredentialsException::new);
        return issueTokens(user);
    }

    public AuthTokens refresh(String rawRefreshToken) {
        RefreshTokenService.RotatedToken rotated = refreshTokenService.rotate(rawRefreshToken);
        return new AuthTokens(
                jwtService.generateAccessToken(rotated.user().getPublicId()),
                rotated.rawToken(),
                jwtService.accessTokenTtlSeconds());
    }

    public void logout(String rawRefreshToken) {
        refreshTokenService.revoke(rawRefreshToken);
    }

    private AuthTokens issueTokens(User user) {
        return new AuthTokens(
                jwtService.generateAccessToken(user.getPublicId()),
                refreshTokenService.create(user),
                jwtService.accessTokenTtlSeconds());
    }

    private String normalize(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
