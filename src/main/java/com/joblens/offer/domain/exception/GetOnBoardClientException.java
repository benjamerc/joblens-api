package com.joblens.offer.domain.exception;

/**
 * Does NOT extend ApplicationException on purpose: that one is for business errors.
 */
public class GetOnBoardClientException extends RuntimeException {
    public GetOnBoardClientException(String message) {
        super(message);
    }

    public GetOnBoardClientException(String message, Throwable cause) {
        super(message, cause);
    }
}
