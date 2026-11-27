package com.joblens.offer.domain.exception;

import com.joblens.infrastructure.exception.ApplicationException;
import com.joblens.infrastructure.exception.ErrorCode;

public class SearchProcessWithoutConfigurationException extends ApplicationException {
    public SearchProcessWithoutConfigurationException() {
        super(ErrorCode.SEARCH_PROCESS_WITHOUT_CONFIGURATION);
    }
}
