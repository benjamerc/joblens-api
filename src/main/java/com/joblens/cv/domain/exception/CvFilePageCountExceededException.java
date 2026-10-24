package com.joblens.cv.domain.exception;

import com.joblens.infrastructure.exception.ErrorCode;

public class CvFilePageCountExceededException extends CvFileException {
    public CvFilePageCountExceededException() {
        super(ErrorCode.CV_FILE_PAGE_COUNT_EXCEEDED);
    }
}
