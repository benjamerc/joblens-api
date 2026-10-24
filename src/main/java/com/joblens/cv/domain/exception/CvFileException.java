package com.joblens.cv.domain.exception;

import com.joblens.infrastructure.exception.ApplicationException;
import com.joblens.infrastructure.exception.ErrorCode;

public abstract class CvFileException extends ApplicationException {
    protected CvFileException(ErrorCode errorCode) {
        super(errorCode);
    }

    protected CvFileException(ErrorCode errorCode, String detail) {
        super(errorCode, detail);
    }
}
