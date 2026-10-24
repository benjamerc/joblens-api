package com.joblens.cv.domain.exception;

import com.joblens.infrastructure.exception.ErrorCode;

public class CvFileSizeExceededException extends CvFileException {
    public CvFileSizeExceededException() {
        super(ErrorCode.CV_FILE_SIZE_EXCEEDED);
    }
}
