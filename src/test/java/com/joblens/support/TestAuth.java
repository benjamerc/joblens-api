package com.joblens.support;

import com.joblens.authentication.api.AuthenticatedUser;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;

import java.util.UUID;

/**
 * Authenticated requests for web slice tests. Each test class stubs its mocked AccessTokenAuthenticator
 * so that ACCESS_TOKEN resolves to AUTHENTICATED_USER.
 */
public final class TestAuth {

    public static final String ACCESS_TOKEN = "valid-access-token";
    public static final AuthenticatedUser AUTHENTICATED_USER =
            new AuthenticatedUser(42L, UUID.fromString("3f2b8c1e-5d4a-4e6f-9a7b-1c2d3e4f5a6b"));

    private TestAuth() {
    }

    public static <B extends AbstractMockHttpServletRequestBuilder<B>> B authenticated(B request) {
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + ACCESS_TOKEN);
    }
}
