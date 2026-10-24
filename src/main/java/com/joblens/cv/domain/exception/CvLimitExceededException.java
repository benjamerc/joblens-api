package com.joblens.cv.domain.exception;

import com.joblens.infrastructure.exception.ApplicationException;
import com.joblens.infrastructure.exception.ErrorCode;

public class CvLimitExceededException extends ApplicationException {
    public CvLimitExceededException() {
        super(ErrorCode.CV_LIMIT_EXCEEDED);
    }
}
