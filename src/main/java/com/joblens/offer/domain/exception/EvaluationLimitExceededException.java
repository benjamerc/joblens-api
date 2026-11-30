package com.joblens.offer.domain.exception;

import com.joblens.infrastructure.exception.ApplicationException;
import com.joblens.infrastructure.exception.ErrorCode;

public class EvaluationLimitExceededException extends ApplicationException {
    public EvaluationLimitExceededException() {
        super(ErrorCode.EVALUATION_LIMIT_EXCEEDED);
    }
}
