package com.joblens.analysis.domain.exception;

import com.joblens.infrastructure.exception.ApplicationException;
import com.joblens.infrastructure.exception.ErrorCode;

public class AnalysisAlreadyExistsException extends ApplicationException {
    public AnalysisAlreadyExistsException() {
        super(ErrorCode.ANALYSIS_ALREADY_EXISTS);
    }
}
