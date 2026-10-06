package com.joblens.authentication.api;

import java.util.Optional;

public interface AccessTokenAuthenticator {

    /**
     * Returns the user if the access token is valid and the user exists; empty otherwise.
     */
    Optional<AuthenticatedUser> authenticate(String accessToken);
}
