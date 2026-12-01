package com.joblens.analysis.domain.exception;

import com.joblens.infrastructure.exception.ApplicationException;
import com.joblens.infrastructure.exception.ErrorCode;

public class SearchProcessForAnalysisNotFoundException extends ApplicationException {
    public SearchProcessForAnalysisNotFoundException() {
        super(ErrorCode.SEARCH_PROCESS_NOT_FOUND);
    }
}
