package com.joblens.cv.domain.exception;

import com.joblens.infrastructure.exception.ErrorCode;

public class CvFileWithoutTextException extends CvFileException {
    public CvFileWithoutTextException() {
        super(ErrorCode.CV_FILE_WITHOUT_TEXT);
    }
}
