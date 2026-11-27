package com.joblens.offer.domain.exception;

import com.joblens.infrastructure.exception.ApplicationException;
import com.joblens.infrastructure.exception.ErrorCode;

public class EvaluationUnavailableException extends ApplicationException {
    public EvaluationUnavailableException() {
        super(ErrorCode.EVALUATION_UNAVAILABLE);
    }
}
