package com.joblens.authentication.domain.exception;

import com.joblens.infrastructure.exception.ApplicationException;
import com.joblens.infrastructure.exception.ErrorCode;

public class InvalidCredentialsException extends ApplicationException {
    public InvalidCredentialsException() {
        super(ErrorCode.INVALID_CREDENTIALS);
    }
}
