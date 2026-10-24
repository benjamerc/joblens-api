package com.joblens.cv.domain.exception;

import com.joblens.infrastructure.exception.ApplicationException;
import com.joblens.infrastructure.exception.ErrorCode;

public class CvNotFoundException extends ApplicationException {
    public CvNotFoundException() {
        super(ErrorCode.CV_NOT_FOUND);
    }
}
