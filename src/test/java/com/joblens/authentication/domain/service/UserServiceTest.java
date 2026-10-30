package com.joblens.authentication.domain.service;

import com.joblens.authentication.api.AuthenticatedUser;
import com.joblens.authentication.domain.entity.User;
import com.joblens.authentication.domain.exception.InvalidCurrentPasswordException;
import com.joblens.authentication.domain.exception.NewPasswordSameAsCurrentException;
import com.joblens.authentication.domain.exception.UserNotFoundException;
import com.joblens.authentication.domain.repository.UserRepository;
import com.joblens.authentication.web.dto.response.UserResponse;
import com.joblens.cv.api.CvApi;
import com.joblens.searchprocess.api.SearchProcessApi;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.Optional;

import static com.joblens.support.TestUsers.persistedUser;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    private static final long USER_ID = 42L;
    private static final String EMAIL = "user@example.com";
    private static final String PASSWORD = "secret-password";
    private static final String PASSWORD_HASH = "hashed-password";
    private static final String NEW_PASSWORD = "new-secret-password";
    private static final String NEW_PASSWORD_HASH = "new-hashed-password";
    private static final Instant CREATED_AT = Instant.parse("2026-01-15T10:00:00Z");
    private static final Instant UPDATED_AT = Instant.parse("2026-02-20T12:30:00Z");

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private RefreshTokenService refreshTokenService;

    @Mock
    private SearchProcessApi searchProcessApi;

    @Mock
    private CvApi cvApi;

    @InjectMocks
    private UserService userService;

    private User user;
    private AuthenticatedUser authenticatedUser;

    @BeforeEach
    void setUp() {
        user = persistedUser(USER_ID, EMAIL, PASSWORD_HASH);
        ReflectionTestUtils.setField(user, "createdAt", CREATED_AT);
        ReflectionTestUtils.setField(user, "updatedAt", UPDATED_AT);
        authenticatedUser = new AuthenticatedUser(USER_ID, user.getPublicId());
    }

    // getAccount

    @Test
    void getAccount_existingUser_returnsUserResponse() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));

        UserResponse response = userService.getAccount(authenticatedUser);

        assertThat(response).isEqualTo(new UserResponse(user.getPublicId(), EMAIL, CREATED_AT, UPDATED_AT));
    }

    @Test
    void getAccount_unknownUser_throwsUserNotFoundException() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.getAccount(authenticatedUser))
                .isInstanceOf(UserNotFoundException.class);
    }

    // changePassword

    @Test
    void changePassword_validPasswords_storesNewPasswordHash() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches(PASSWORD, PASSWORD_HASH)).thenReturn(true);
        when(passwordEncoder.encode(NEW_PASSWORD)).thenReturn(NEW_PASSWORD_HASH);

        userService.changePassword(authenticatedUser, PASSWORD, NEW_PASSWORD);

        assertThat(user.getPasswordHash())
                .isEqualTo(NEW_PASSWORD_HASH)
                .isNotEqualTo(NEW_PASSWORD);
    }

    @Test
    void changePassword_validPasswords_revokesAllRefreshTokens() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches(PASSWORD, PASSWORD_HASH)).thenReturn(true);
        when(passwordEncoder.encode(NEW_PASSWORD)).thenReturn(NEW_PASSWORD_HASH);

        userService.changePassword(authenticatedUser, PASSWORD, NEW_PASSWORD);

        verify(refreshTokenService).revokeAllForUser(USER_ID);
    }

    @Test
    void changePassword_unknownUser_throwsUserNotFoundException() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.changePassword(authenticatedUser, PASSWORD, NEW_PASSWORD))
                .isInstanceOf(UserNotFoundException.class);
        verify(refreshTokenService, never()).revokeAllForUser(anyLong());
    }

    @Test
    void changePassword_wrongCurrentPassword_throwsInvalidCurrentPasswordException() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrong-password", PASSWORD_HASH)).thenReturn(false);

        assertThatThrownBy(() -> userService.changePassword(authenticatedUser, "wrong-password", NEW_PASSWORD))
                .isInstanceOf(InvalidCurrentPasswordException.class);
    }

    @Test
    void changePassword_wrongCurrentPassword_keepsHashAndSessions() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrong-password", PASSWORD_HASH)).thenReturn(false);

        assertThatThrownBy(() -> userService.changePassword(authenticatedUser, "wrong-password", NEW_PASSWORD))
                .isInstanceOf(InvalidCurrentPasswordException.class);
        assertThat(user.getPasswordHash()).isEqualTo(PASSWORD_HASH);
        verify(passwordEncoder, never()).encode(anyString());
        verify(refreshTokenService, never()).revokeAllForUser(anyLong());
    }

    @Test
    void changePassword_newPasswordSameAsCurrent_throwsNewPasswordSameAsCurrentException() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches(PASSWORD, PASSWORD_HASH)).thenReturn(true);

        assertThatThrownBy(() -> userService.changePassword(authenticatedUser, PASSWORD, PASSWORD))
                .isInstanceOf(NewPasswordSameAsCurrentException.class);
    }

    @Test
    void changePassword_newPasswordSameAsCurrent_keepsHashAndSessions() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches(PASSWORD, PASSWORD_HASH)).thenReturn(true);

        assertThatThrownBy(() -> userService.changePassword(authenticatedUser, PASSWORD, PASSWORD))
                .isInstanceOf(NewPasswordSameAsCurrentException.class);
        assertThat(user.getPasswordHash()).isEqualTo(PASSWORD_HASH);
        verify(passwordEncoder, never()).encode(anyString());
        verify(refreshTokenService, never()).revokeAllForUser(anyLong());
    }

    @Test
    void changePassword_wrongCurrentPasswordEqualToNewPassword_throwsInvalidCurrentPasswordException() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrong-password", PASSWORD_HASH)).thenReturn(false);

        assertThatThrownBy(() -> userService.changePassword(authenticatedUser, "wrong-password", "wrong-password"))
                .isInstanceOf(InvalidCurrentPasswordException.class);
    }

    // deleteAccount

    @Test
    void deleteAccount_correctPassword_deletesRefreshTokensSearchProcessesCvsAndThenUser() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches(PASSWORD, PASSWORD_HASH)).thenReturn(true);

        userService.deleteAccount(authenticatedUser, PASSWORD);

        InOrder inOrder = inOrder(refreshTokenService, searchProcessApi, cvApi, userRepository);
        inOrder.verify(refreshTokenService).deleteAllForUser(USER_ID);
        inOrder.verify(searchProcessApi).deleteAllForUser(USER_ID);
        inOrder.verify(cvApi).deleteAllForUser(USER_ID);
        inOrder.verify(userRepository).delete(user);
    }

    @Test
    void deleteAccount_unknownUser_throwsUserNotFoundException() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.deleteAccount(authenticatedUser, PASSWORD))
                .isInstanceOf(UserNotFoundException.class);
        verify(refreshTokenService, never()).deleteAllForUser(anyLong());
        verify(searchProcessApi, never()).deleteAllForUser(anyLong());
        verify(cvApi, never()).deleteAllForUser(anyLong());
        verify(userRepository, never()).delete(any());
    }

    @Test
    void deleteAccount_wrongPassword_throwsInvalidCurrentPasswordException() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrong-password", PASSWORD_HASH)).thenReturn(false);

        assertThatThrownBy(() -> userService.deleteAccount(authenticatedUser, "wrong-password"))
                .isInstanceOf(InvalidCurrentPasswordException.class);
    }

    @Test
    void deleteAccount_wrongPassword_doesNotDeleteAnything() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrong-password", PASSWORD_HASH)).thenReturn(false);

        assertThatThrownBy(() -> userService.deleteAccount(authenticatedUser, "wrong-password"))
                .isInstanceOf(InvalidCurrentPasswordException.class);
        verify(refreshTokenService, never()).deleteAllForUser(anyLong());
        verify(searchProcessApi, never()).deleteAllForUser(anyLong());
        verify(cvApi, never()).deleteAllForUser(anyLong());
        verify(userRepository, never()).delete(any());
    }
}
