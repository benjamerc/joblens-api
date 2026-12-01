package com.joblens.analysis.domain.exception;

import com.joblens.infrastructure.exception.ApplicationException;
import com.joblens.infrastructure.exception.ErrorCode;

public class AnalysisLimitExceededException extends ApplicationException {
    public AnalysisLimitExceededException() {
        super(ErrorCode.ANALYSIS_LIMIT_EXCEEDED);
    }
}
