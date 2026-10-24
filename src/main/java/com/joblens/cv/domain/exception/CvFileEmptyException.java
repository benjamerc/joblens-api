package com.joblens.cv.domain.exception;

import com.joblens.infrastructure.exception.ErrorCode;

public class CvFileEmptyException extends CvFileException {
    public CvFileEmptyException() {
        super(ErrorCode.CV_FILE_EMPTY);
    }
}
