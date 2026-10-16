package com.joblens.authentication.domain.service;

import com.joblens.authentication.domain.entity.User;
import com.joblens.authentication.domain.exception.EmailAlreadyExistsException;
import com.joblens.authentication.domain.exception.InvalidCredentialsException;
import com.joblens.authentication.domain.exception.RefreshTokenRevokedException;
import com.joblens.authentication.domain.repository.UserRepository;
import com.joblens.authentication.infrastructure.security.JwtService;
import com.joblens.authentication.web.dto.response.AuthResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final String EMAIL = "user@example.com";
    private static final String PASSWORD = "secret-password";
    private static final String PASSWORD_HASH = "hashed-password";
    private static final long TTL_SECONDS = 900L;

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private JwtService jwtService;

    @Mock
    private RefreshTokenService refreshTokenService;

    @InjectMocks
    private AuthService authService;

    @Test
    void register_mixedCaseEmailWithSpaces_savesNormalizedEmail() {
        when(userRepository.existsByEmail(EMAIL)).thenReturn(false);
        when(passwordEncoder.encode(PASSWORD)).thenReturn(PASSWORD_HASH);

        authService.register("  User@Example.COM ", PASSWORD);

        assertThat(captureSavedUser().getEmail()).isEqualTo(EMAIL);
    }

    @Test
    void register_newEmail_savesPasswordHashNotRawPassword() {
        when(userRepository.existsByEmail(EMAIL)).thenReturn(false);
        when(passwordEncoder.encode(PASSWORD)).thenReturn(PASSWORD_HASH);

        authService.register(EMAIL, PASSWORD);

        assertThat(captureSavedUser().getPasswordHash())
                .isEqualTo(PASSWORD_HASH)
                .isNotEqualTo(PASSWORD);
    }

    @Test
    void register_existingEmail_throwsEmailAlreadyExistsException() {
        when(userRepository.existsByEmail(EMAIL)).thenReturn(true);

        assertThatThrownBy(() -> authService.register(EMAIL, PASSWORD))
                .isInstanceOf(EmailAlreadyExistsException.class);
    }

    @Test
    void register_existingEmail_doesNotSaveUser() {
        when(userRepository.existsByEmail(EMAIL)).thenReturn(true);

        assertThatThrownBy(() -> authService.register(EMAIL, PASSWORD))
                .isInstanceOf(EmailAlreadyExistsException.class);
        verify(userRepository, never()).saveAndFlush(any());
    }

    @Test
    void register_concurrentInsertViolatesUniqueConstraint_throwsEmailAlreadyExistsException() {
        when(userRepository.existsByEmail(EMAIL)).thenReturn(false);
        when(passwordEncoder.encode(PASSWORD)).thenReturn(PASSWORD_HASH);
        when(userRepository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("duplicate key"));

        assertThatThrownBy(() -> authService.register(EMAIL, PASSWORD))
                .isInstanceOf(EmailAlreadyExistsException.class);
    }

    @Test
    void login_validCredentials_returnsTokens() {
        User user = new User(EMAIL, PASSWORD_HASH);
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches(PASSWORD, PASSWORD_HASH)).thenReturn(true);
        when(jwtService.generateAccessToken(user.getPublicId())).thenReturn("access-token");
        when(refreshTokenService.create(user)).thenReturn("refresh-token");
        when(jwtService.accessTokenTtlSeconds()).thenReturn(TTL_SECONDS);

        AuthResponse tokens = authService.login(EMAIL, PASSWORD);

        assertThat(tokens).isEqualTo(new AuthResponse("access-token", "refresh-token", TTL_SECONDS));
    }

    @Test
    void login_unknownEmail_throwsInvalidCredentialsException() {
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.login(EMAIL, PASSWORD))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void login_wrongPassword_throwsInvalidCredentialsException() {
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(new User(EMAIL, PASSWORD_HASH)));
        when(passwordEncoder.matches("wrong-password", PASSWORD_HASH)).thenReturn(false);

        assertThatThrownBy(() -> authService.login(EMAIL, "wrong-password"))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void login_wrongPassword_doesNotIssueRefreshToken() {
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(new User(EMAIL, PASSWORD_HASH)));
        when(passwordEncoder.matches("wrong-password", PASSWORD_HASH)).thenReturn(false);

        assertThatThrownBy(() -> authService.login(EMAIL, "wrong-password"))
                .isInstanceOf(InvalidCredentialsException.class);
        verify(refreshTokenService, never()).create(any());
    }

    @Test
    void login_mixedCaseEmailWithSpaces_looksUpNormalizedEmail() {
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.login("  User@Example.COM ", PASSWORD))
                .isInstanceOf(InvalidCredentialsException.class);
        verify(userRepository).findByEmail(EMAIL);
    }

    @Test
    void refresh_validRefreshToken_returnsNewAccessTokenAndRotatedRefreshToken() {
        User user = new User(EMAIL, PASSWORD_HASH);
        when(refreshTokenService.rotate("old-refresh"))
                .thenReturn(new RefreshTokenService.RotatedToken(user, "new-refresh"));
        when(jwtService.generateAccessToken(user.getPublicId())).thenReturn("access-token");
        when(jwtService.accessTokenTtlSeconds()).thenReturn(TTL_SECONDS);

        AuthResponse tokens = authService.refresh("old-refresh");

        assertThat(tokens).isEqualTo(new AuthResponse("access-token", "new-refresh", TTL_SECONDS));
    }

    @Test
    void refresh_rotationFails_propagatesException() {
        when(refreshTokenService.rotate("old-refresh")).thenThrow(new RefreshTokenRevokedException());

        assertThatThrownBy(() -> authService.refresh("old-refresh"))
                .isInstanceOf(RefreshTokenRevokedException.class);
    }

    @Test
    void logout_refreshToken_revokesIt() {
        authService.logout("refresh-token");

        verify(refreshTokenService).revoke("refresh-token");
    }

    private User captureSavedUser() {
        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).saveAndFlush(captor.capture());
        return captor.getValue();
    }
}
