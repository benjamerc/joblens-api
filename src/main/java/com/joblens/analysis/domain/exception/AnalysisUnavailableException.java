package com.joblens.analysis.domain.exception;

import com.joblens.infrastructure.exception.ApplicationException;
import com.joblens.infrastructure.exception.ErrorCode;

public class AnalysisUnavailableException extends ApplicationException {
    public AnalysisUnavailableException() {
        super(ErrorCode.ANALYSIS_UNAVAILABLE);
    }
}
