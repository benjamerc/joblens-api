package com.joblens.cv.domain.exception;

import com.joblens.infrastructure.exception.ErrorCode;

public class CvFileInvalidFormatException extends CvFileException {
    public CvFileInvalidFormatException(String detail) {
        super(ErrorCode.CV_FILE_INVALID_FORMAT, detail);
    }
}
