package com.joblens.infrastructure.exception;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ErrorCode {

    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "Invalid email or password"),
    EMAIL_ALREADY_EXISTS(HttpStatus.CONFLICT, "This email is already registered"),
    REFRESH_TOKEN_INVALID(HttpStatus.UNAUTHORIZED, "The refresh token is invalid"),
    USER_NOT_FOUND(HttpStatus.NOT_FOUND, "User not found"),
    INVALID_CURRENT_PASSWORD(HttpStatus.BAD_REQUEST, "The current password is incorrect"),
    NEW_PASSWORD_SAME_AS_CURRENT(HttpStatus.BAD_REQUEST, "The new password must be different from the current one"),
    ACCESS_DENIED(HttpStatus.FORBIDDEN, "Access denied"),
    ACCESS_TOKEN_INVALID(HttpStatus.UNAUTHORIZED, "The access token is invalid or has expired"),
    INVALID_REQUEST_BODY(HttpStatus.BAD_REQUEST, "Malformed JSON in request body"),
    MISSING_REQUEST_PARAMETER(HttpStatus.BAD_REQUEST, "Missing required request parameter"),
    INVALID_REQUEST_PARAMETER(HttpStatus.BAD_REQUEST, "Invalid request parameter value"),
    VALIDATION_ERROR(HttpStatus.BAD_REQUEST, "Validation failed for the request"),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "Internal server error. Please try again later");

    private final HttpStatus status;
    private final String defaultMessage;
}
