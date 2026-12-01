package com.joblens.analysis.domain.exception;

import com.joblens.infrastructure.exception.ApplicationException;
import com.joblens.infrastructure.exception.ErrorCode;

public class OfferForAnalysisNotFoundException extends ApplicationException {
    public OfferForAnalysisNotFoundException() {
        super(ErrorCode.OFFER_NOT_FOUND);
    }
}
