package com.joblens.authentication.domain.exception;

import com.joblens.infrastructure.exception.ApplicationException;
import com.joblens.infrastructure.exception.ErrorCode;

public abstract class RefreshTokenException extends ApplicationException {
    protected RefreshTokenException(String detail) {
        super(ErrorCode.REFRESH_TOKEN_INVALID, detail);
    }
}
