package com.joblens.analysis.domain.exception;

import com.joblens.infrastructure.exception.ApplicationException;
import com.joblens.infrastructure.exception.ErrorCode;

public class SearchProcessWithoutConfigurationForAnalysisException extends ApplicationException {
    public SearchProcessWithoutConfigurationForAnalysisException() {
        super(ErrorCode.SEARCH_PROCESS_WITHOUT_CONFIGURATION);
    }
}
