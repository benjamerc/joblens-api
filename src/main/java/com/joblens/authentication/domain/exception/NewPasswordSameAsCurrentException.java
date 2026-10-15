package com.joblens.authentication.domain.exception;

import com.joblens.infrastructure.exception.ApplicationException;
import com.joblens.infrastructure.exception.ErrorCode;

public class NewPasswordSameAsCurrentException extends ApplicationException {
    public NewPasswordSameAsCurrentException() {
        super(ErrorCode.NEW_PASSWORD_SAME_AS_CURRENT);
    }
}
