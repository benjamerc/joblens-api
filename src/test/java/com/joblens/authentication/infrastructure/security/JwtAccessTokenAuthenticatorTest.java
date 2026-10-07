package com.joblens.authentication.infrastructure.security;

import com.joblens.authentication.api.AuthenticatedUser;
import com.joblens.authentication.domain.entity.User;
import com.joblens.authentication.domain.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JwtAccessTokenAuthenticatorTest {

    private static final String TOKEN = "access-token";

    @Mock
    private JwtService jwtService;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private JwtAccessTokenAuthenticator authenticator;

    @Test
    void authenticate_validTokenAndExistingUser_returnsAuthenticatedUser() {
        User user = new User("user@example.com", "hash");
        ReflectionTestUtils.setField(user, "id", 42L);
        when(jwtService.extractUserPublicId(TOKEN)).thenReturn(Optional.of(user.getPublicId()));
        when(userRepository.findByPublicId(user.getPublicId())).thenReturn(Optional.of(user));

        Optional<AuthenticatedUser> result = authenticator.authenticate(TOKEN);

        assertThat(result).contains(new AuthenticatedUser(42L, user.getPublicId()));
    }

    @Test
    void authenticate_validTokenAndUnknownUser_returnsEmpty() {
        UUID publicId = UUID.randomUUID();
        when(jwtService.extractUserPublicId(TOKEN)).thenReturn(Optional.of(publicId));
        when(userRepository.findByPublicId(publicId)).thenReturn(Optional.empty());

        assertThat(authenticator.authenticate(TOKEN)).isEmpty();
    }

    @Test
    void authenticate_invalidToken_returnsEmpty() {
        when(jwtService.extractUserPublicId(TOKEN)).thenReturn(Optional.empty());

        assertThat(authenticator.authenticate(TOKEN)).isEmpty();
    }

    @Test
    void authenticate_invalidToken_doesNotQueryRepository() {
        when(jwtService.extractUserPublicId(TOKEN)).thenReturn(Optional.empty());

        authenticator.authenticate(TOKEN);

        verify(userRepository, never()).findByPublicId(any());
    }
}
