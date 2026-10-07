package com.joblens.infrastructure.security;

import com.joblens.authentication.api.AccessTokenAuthenticator;
import com.joblens.authentication.api.AuthenticatedUser;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JwtAuthenticationFilterTest {

    private static final String TOKEN = "access-token";

    @Mock
    private AccessTokenAuthenticator accessTokenAuthenticator;

    @Mock
    private FilterChain filterChain;

    private JwtAuthenticationFilter filter;
    private MockHttpServletRequest request;
    private MockHttpServletResponse response;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.clearContext();
        filter = new JwtAuthenticationFilter(accessTokenAuthenticator);
        request = new MockHttpServletRequest();
        response = new MockHttpServletResponse();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void doFilter_noAuthorizationHeader_doesNotAuthenticate() throws Exception {
        filter.doFilter(request, response, filterChain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        verify(accessTokenAuthenticator, never()).authenticate(anyString());
    }

    @Test
    void doFilter_noAuthorizationHeader_continuesChain() throws Exception {
        filter.doFilter(request, response, filterChain);

        verify(filterChain).doFilter(request, response);
    }

    @Test
    void doFilter_nonBearerScheme_doesNotAuthenticate() throws Exception {
        request.addHeader(HttpHeaders.AUTHORIZATION, "Basic dXNlcjpwYXNz");

        filter.doFilter(request, response, filterChain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        verify(accessTokenAuthenticator, never()).authenticate(anyString());
    }

    @Test
    void doFilter_lowercaseBearerPrefix_doesNotAuthenticate() throws Exception {
        request.addHeader(HttpHeaders.AUTHORIZATION, "bearer " + TOKEN);

        filter.doFilter(request, response, filterChain);

        verify(accessTokenAuthenticator, never()).authenticate(anyString());
    }

    @Test
    void doFilter_nonBearerScheme_continuesChain() throws Exception {
        request.addHeader(HttpHeaders.AUTHORIZATION, "Basic dXNlcjpwYXNz");

        filter.doFilter(request, response, filterChain);

        verify(filterChain).doFilter(request, response);
    }

    @Test
    void doFilter_invalidToken_doesNotAuthenticate() throws Exception {
        request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN);
        when(accessTokenAuthenticator.authenticate(TOKEN)).thenReturn(Optional.empty());

        filter.doFilter(request, response, filterChain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void doFilter_invalidToken_continuesChain() throws Exception {
        request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN);
        when(accessTokenAuthenticator.authenticate(TOKEN)).thenReturn(Optional.empty());

        filter.doFilter(request, response, filterChain);

        verify(filterChain).doFilter(request, response);
    }

    @Test
    void doFilter_validToken_setsAuthenticatedUserAsPrincipal() throws Exception {
        AuthenticatedUser user = new AuthenticatedUser(42L, UUID.randomUUID());
        request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN);
        when(accessTokenAuthenticator.authenticate(TOKEN)).thenReturn(Optional.of(user));

        filter.doFilter(request, response, filterChain);

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        assertThat(authentication).isNotNull();
        assertThat(authentication.isAuthenticated()).isTrue();
        assertThat(authentication.getPrincipal()).isEqualTo(user);
    }

    @Test
    void doFilter_validToken_continuesChain() throws Exception {
        request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN);
        when(accessTokenAuthenticator.authenticate(TOKEN))
                .thenReturn(Optional.of(new AuthenticatedUser(42L, UUID.randomUUID())));

        filter.doFilter(request, response, filterChain);

        verify(filterChain).doFilter(request, response);
    }

    @Test
    void doFilter_tokenWithSurroundingSpaces_authenticatesTrimmedToken() throws Exception {
        request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer   " + TOKEN + "  ");
        when(accessTokenAuthenticator.authenticate(TOKEN)).thenReturn(Optional.empty());

        filter.doFilter(request, response, filterChain);

        verify(accessTokenAuthenticator).authenticate(TOKEN);
    }

    @Test
    void doFilter_existingAuthentication_keepsExistingAuthentication() throws Exception {
        Authentication existing = new TestingAuthenticationToken("existing", null, "ROLE_USER");
        SecurityContextHolder.getContext().setAuthentication(existing);
        request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN);

        filter.doFilter(request, response, filterChain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isSameAs(existing);
        verify(accessTokenAuthenticator, never()).authenticate(anyString());
    }
}
