package com.joblens.offer.domain.exception;

import com.joblens.infrastructure.exception.ApplicationException;
import com.joblens.infrastructure.exception.ErrorCode;

public class OfferNotFoundException extends ApplicationException {
    public OfferNotFoundException() {
        super(ErrorCode.OFFER_NOT_FOUND);
    }
}
