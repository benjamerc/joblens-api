package com.joblens.offer.domain.exception;

/**
 * Any failure of an LLM call, whatever the provider.
 * Does NOT extend ApplicationException on purpose: that one is for business errors.
 */
public class LlmClientException extends RuntimeException {
    public LlmClientException(String message) {
        super(message);
    }

    public LlmClientException(String message, Throwable cause) {
        super(message, cause);
    }
}
