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
    MISSING_REQUEST_PART(HttpStatus.BAD_REQUEST, "Missing required request part"),
    UNSUPPORTED_MEDIA_TYPE(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Content type not supported"),
    VALIDATION_ERROR(HttpStatus.BAD_REQUEST, "Validation failed for the request"),
    CV_FILE_EMPTY(HttpStatus.BAD_REQUEST, "The CV file is empty"),
    CV_FILE_SIZE_EXCEEDED(HttpStatus.CONTENT_TOO_LARGE, "The CV file exceeds the maximum allowed size"),
    CV_FILE_INVALID_FORMAT(HttpStatus.BAD_REQUEST, "The CV file must be a valid PDF"),
    CV_FILE_ENCRYPTED(HttpStatus.BAD_REQUEST, "The CV file is password-protected and cannot be read"),
    CV_FILE_WITHOUT_TEXT(HttpStatus.BAD_REQUEST, "The CV file contains no extractable text"),
    CV_FILE_NAME_INVALID(HttpStatus.BAD_REQUEST, "The CV file name is invalid"),
    CV_FILE_PAGE_COUNT_EXCEEDED(HttpStatus.BAD_REQUEST, "The CV file exceeds the maximum allowed number of pages"),
    CV_FILE_TEXT_LENGTH_EXCEEDED(HttpStatus.BAD_REQUEST, "The text of the CV file exceeds the maximum allowed length"),
    CV_LIMIT_EXCEEDED(HttpStatus.CONFLICT, "You have reached the maximum number of CVs allowed"),
    CV_NOT_FOUND(HttpStatus.NOT_FOUND, "CV not found"),
    SEARCH_PROCESS_NOT_FOUND(HttpStatus.NOT_FOUND, "Search process not found"),
    SEARCH_PROCESS_LIMIT_REACHED(HttpStatus.CONFLICT, "You have reached the maximum number of search processes allowed"),
    CONFIGURATION_NOT_FOUND(HttpStatus.NOT_FOUND, "Configuration not found"),
    OFFER_NOT_FOUND(HttpStatus.NOT_FOUND, "Offer not found"),
    SEARCH_PROCESS_WITHOUT_CONFIGURATION(HttpStatus.CONFLICT, "The search process has no configuration"),
    EVALUATION_ALREADY_EXISTS(HttpStatus.CONFLICT,
            "The offer is already evaluated with the current configuration of the search process"),
    EVALUATION_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE,
            "The offer could not be evaluated right now. Please try again later"),
    EVALUATION_LIMIT_EXCEEDED(HttpStatus.TOO_MANY_REQUESTS,
            "You have reached the maximum number of offer evaluations allowed per day. Please try again later"),
    SEARCH_PROCESS_WITHOUT_CV(HttpStatus.CONFLICT, "The search process has no CV"),
    ANALYSIS_ALREADY_EXISTS(HttpStatus.CONFLICT,
            "The offer is already analyzed with the current configuration and CV of the search process"),
    ANALYSIS_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE,
            "The offer could not be analyzed right now. Please try again later"),
    ANALYSIS_LIMIT_EXCEEDED(HttpStatus.TOO_MANY_REQUESTS,
            "You have reached the maximum number of offer analyses allowed per day. Please try again later"),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "Internal server error. Please try again later");

    private final HttpStatus status;
    private final String defaultMessage;
}
