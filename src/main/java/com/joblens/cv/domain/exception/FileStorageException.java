package com.joblens.cv.domain.exception;

/**
 * Does NOT extend ApplicationException on purpose: that one is for business errors.
 */
public class FileStorageException extends RuntimeException {
    public FileStorageException(String message) {
        super(message);
    }

    public FileStorageException(String message, Throwable cause) {
        super(message, cause);
    }
}
