package com.joblens.infrastructure.exception;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

@Slf4j
@RestControllerAdvice
@RequiredArgsConstructor
public class GlobalExceptionHandler {

    private final ErrorResponseFactory errors;

    @ExceptionHandler(ApplicationException.class)
    public ResponseEntity<ApiError> handleApplication(ApplicationException ex, HttpServletRequest request) {
        log.warn("{}: {}", ex.getErrorCode(), ex.getMessage());
        return errors.build(ex.getErrorCode(), request);
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ApiError> handleAuthentication(AuthenticationException ex, HttpServletRequest request) {
        return errors.build(ErrorCode.ACCESS_TOKEN_INVALID, request);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiError> handleAccessDenied(AccessDeniedException ex, HttpServletRequest request) {
        return errors.build(ErrorCode.ACCESS_DENIED, request);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> handleValidation(MethodArgumentNotValidException ex, HttpServletRequest request) {
        return errors.build(ErrorCode.VALIDATION_ERROR, request, FieldErrorMapper.from(ex.getBindingResult()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiError> handleUnreadable(HttpMessageNotReadableException ex, HttpServletRequest request) {
        return errors.build(ErrorCode.INVALID_REQUEST_BODY, request);
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ApiError> handleMissingParam(MissingServletRequestParameterException ex, HttpServletRequest request) {
        return errors.build(ErrorCode.MISSING_REQUEST_PARAMETER, request);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiError> handleTypeMismatch(MethodArgumentTypeMismatchException ex, HttpServletRequest request) {
        return errors.build(ErrorCode.INVALID_REQUEST_PARAMETER, request);
    }

    // Thrown when a constraint on a controller method parameter fails (e.g. @Min on a @RequestParam).
    // Today only request params carry such constraints; @Valid @RequestBody still throws
    // MethodArgumentNotValidException unless its method also has constrained params.
    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<ApiError> handleMethodValidation(HandlerMethodValidationException ex,
                                                           HttpServletRequest request) {
        return errors.build(ErrorCode.INVALID_REQUEST_PARAMETER, request);
    }

    @ExceptionHandler(MissingServletRequestPartException.class)
    public ResponseEntity<ApiError> handleMissingPart(MissingServletRequestPartException ex, HttpServletRequest request) {
        return errors.build(ErrorCode.MISSING_REQUEST_PART, request);
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ApiError> handleUnsupportedMediaType(HttpMediaTypeNotSupportedException ex,
                                                               HttpServletRequest request) {
        ResponseEntity<ApiError> response = errors.build(ErrorCode.UNSUPPORTED_MEDIA_TYPE, request);
        // Keeps the Accept header Spring would send with the supported media types.
        return ResponseEntity.status(response.getStatusCode()).headers(response.getHeaders()).headers(ex.getHeaders())
                .body(response.getBody());
    }

    // Today the only multipart endpoint is POST /cvs (a single PDF per request),
    // so an oversized upload is always an oversized CV. If another upload endpoint
    // is added, replace this with a generic code or resolve it per endpoint.
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiError> handleMaxUploadSize(MaxUploadSizeExceededException ex, HttpServletRequest request) {
        return errors.build(ErrorCode.CV_FILE_SIZE_EXCEEDED, request);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> handleUnexpected(Exception ex, HttpServletRequest request) throws Exception {
        if (ex instanceof ErrorResponse) {
            throw ex;
        }
        log.error("Unexpected error on {}", request.getRequestURI(), ex);
        return errors.build(ErrorCode.INTERNAL_ERROR, request);
    }
}
