package com.joblens.offer.domain.exception;

import com.joblens.infrastructure.exception.ApplicationException;
import com.joblens.infrastructure.exception.ErrorCode;

public class EvaluationAlreadyExistsException extends ApplicationException {
    public EvaluationAlreadyExistsException() {
        super(ErrorCode.EVALUATION_ALREADY_EXISTS);
    }
}
