package com.joblens.infrastructure.exception;

import jakarta.servlet.RequestDispatcher;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ErrorResponseFactoryTest {

    private final ErrorResponseFactory factory = new ErrorResponseFactory();

    @Test
    void build_errorCode_usesStatusOfCode() {
        ResponseEntity<ApiError> response = factory.build(ErrorCode.EMAIL_ALREADY_EXISTS, request("/auth/register"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void build_errorCode_bodyContainsCodeAndDefaultMessage() {
        ApiError body = factory.build(ErrorCode.INVALID_CREDENTIALS, request("/auth/login")).getBody();

        assertThat(body).isNotNull();
        assertThat(body.code()).isEqualTo(ErrorCode.INVALID_CREDENTIALS);
        assertThat(body.message()).isEqualTo(ErrorCode.INVALID_CREDENTIALS.getDefaultMessage());
    }

    @Test
    void build_regularRequest_usesRequestUriAsPath() {
        ApiError body = factory.build(ErrorCode.INVALID_CREDENTIALS, request("/auth/login")).getBody();

        assertThat(body).isNotNull();
        assertThat(body.path()).isEqualTo("/auth/login");
    }

    @Test
    void build_errorDispatch_usesOriginalRequestUriAsPath() {
        MockHttpServletRequest request = request("/error");
        request.setAttribute(RequestDispatcher.ERROR_REQUEST_URI, "/auth/login");

        ApiError body = factory.build(ErrorCode.INTERNAL_ERROR, request).getBody();

        assertThat(body).isNotNull();
        assertThat(body.path()).isEqualTo("/auth/login");
    }

    @Test
    void build_errorCode_setsCurrentTimestamp() {
        Instant before = Instant.now();
        ApiError body = factory.build(ErrorCode.INTERNAL_ERROR, request("/x")).getBody();
        Instant after = Instant.now();

        assertThat(body).isNotNull();
        assertThat(body.timestamp()).isBetween(before, after);
    }

    @Test
    void build_withoutDetails_returnsEmptyDetails() {
        ApiError body = factory.build(ErrorCode.INTERNAL_ERROR, request("/x")).getBody();

        assertThat(body).isNotNull();
        assertThat(body.details()).isEmpty();
    }

    @Test
    void build_withDetails_includesDetails() {
        List<ApiFieldError> details = List.of(new ApiFieldError("email", "must be a well-formed email address"));

        ApiError body = factory.build(ErrorCode.VALIDATION_ERROR, request("/auth/register"), details).getBody();

        assertThat(body).isNotNull();
        assertThat(body.details()).containsExactlyElementsOf(details);
    }

    private static MockHttpServletRequest request(String uri) {
        return new MockHttpServletRequest("POST", uri);
    }
}
