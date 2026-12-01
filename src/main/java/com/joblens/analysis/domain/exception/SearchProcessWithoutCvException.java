package com.joblens.analysis.domain.exception;

import com.joblens.infrastructure.exception.ApplicationException;
import com.joblens.infrastructure.exception.ErrorCode;

public class SearchProcessWithoutCvException extends ApplicationException {
    public SearchProcessWithoutCvException() {
        super(ErrorCode.SEARCH_PROCESS_WITHOUT_CV);
    }
}
