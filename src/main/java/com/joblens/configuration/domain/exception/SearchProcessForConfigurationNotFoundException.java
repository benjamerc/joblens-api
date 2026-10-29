package com.joblens.configuration.domain.exception;

import com.joblens.infrastructure.exception.ApplicationException;
import com.joblens.infrastructure.exception.ErrorCode;

/**
 * The search process the configuration is created for does not exist or belongs to another user.
 */
public class SearchProcessForConfigurationNotFoundException extends ApplicationException {
    public SearchProcessForConfigurationNotFoundException() {
        super(ErrorCode.SEARCH_PROCESS_NOT_FOUND);
    }
}
