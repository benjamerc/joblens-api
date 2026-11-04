package com.joblens.offer.domain.exception;

import com.joblens.infrastructure.exception.ApplicationException;
import com.joblens.infrastructure.exception.ErrorCode;

public class SearchProcessForOfferNotFoundException extends ApplicationException {
    public SearchProcessForOfferNotFoundException() {
        super(ErrorCode.SEARCH_PROCESS_NOT_FOUND);
    }
}
