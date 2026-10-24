package com.joblens.cv.domain.exception;

import com.joblens.infrastructure.exception.ErrorCode;

public class CvFileNameInvalidException extends CvFileException {
    public CvFileNameInvalidException() {
        super(ErrorCode.CV_FILE_NAME_INVALID);
    }
}
