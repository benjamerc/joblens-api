package com.joblens.cv.domain.exception;

import com.joblens.infrastructure.exception.ErrorCode;

public class CvFileEncryptedException extends CvFileException {
    public CvFileEncryptedException() {
        super(ErrorCode.CV_FILE_ENCRYPTED);
    }
}
