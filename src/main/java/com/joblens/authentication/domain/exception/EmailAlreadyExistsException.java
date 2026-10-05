package com.joblens.authentication.domain.exception;

import com.joblens.infrastructure.exception.ApplicationException;
import com.joblens.infrastructure.exception.ErrorCode;

public class EmailAlreadyExistsException extends ApplicationException {
    public EmailAlreadyExistsException() {
        super(ErrorCode.EMAIL_ALREADY_EXISTS);
    }
}
