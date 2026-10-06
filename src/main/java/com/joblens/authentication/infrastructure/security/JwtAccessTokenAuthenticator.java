package com.joblens.authentication.infrastructure.security;

import com.joblens.authentication.api.AccessTokenAuthenticator;
import com.joblens.authentication.api.AuthenticatedUser;
import com.joblens.authentication.domain.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
@RequiredArgsConstructor
public class JwtAccessTokenAuthenticator implements AccessTokenAuthenticator {

    private final JwtService jwtService;
    private final UserRepository userRepository;

    @Override
    public Optional<AuthenticatedUser> authenticate(String accessToken) {
        return jwtService.extractUserPublicId(accessToken)
                .flatMap(userRepository::findByPublicId)
                .map(user -> new AuthenticatedUser(user.getId(), user.getPublicId()));
    }
}
