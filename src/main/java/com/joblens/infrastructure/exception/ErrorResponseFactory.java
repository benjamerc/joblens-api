package com.joblens.infrastructure.exception;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

@Component
@RequiredArgsConstructor
public class ErrorResponseFactory {

    private final Clock clock;

    public ResponseEntity<ApiError> build(ErrorCode code, HttpServletRequest request) {
        return build(code, request, List.of());
    }

    public ResponseEntity<ApiError> build(ErrorCode code, HttpServletRequest request,
                                          List<ApiFieldError> details) {
        ApiError body = new ApiError(code, code.getDefaultMessage(), resolvePath(request), Instant.now(clock), details);
        // A preset Content-Type skips content negotiation, so the error is JSON whatever the Accept header says.
        return ResponseEntity.status(code.getStatus()).contentType(MediaType.APPLICATION_JSON).body(body);
    }

    private String resolvePath(HttpServletRequest request) {
        Object errorUri = request.getAttribute(RequestDispatcher.ERROR_REQUEST_URI);
        return errorUri != null ? errorUri.toString() : request.getRequestURI();
    }
}
