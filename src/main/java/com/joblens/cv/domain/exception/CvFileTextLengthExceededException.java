package com.joblens.cv.domain.exception;

import com.joblens.infrastructure.exception.ErrorCode;

public class CvFileTextLengthExceededException extends CvFileException {
    public CvFileTextLengthExceededException() {
        super(ErrorCode.CV_FILE_TEXT_LENGTH_EXCEEDED);
    }
}
