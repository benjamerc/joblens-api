package com.joblens.cv.domain.exception;

/**
 * Does NOT extend ApplicationException on purpose: that one is for business errors.
 */
public class CvReadException extends RuntimeException {
    public CvReadException(String message, Throwable cause) {
        super(message, cause);
    }
}
