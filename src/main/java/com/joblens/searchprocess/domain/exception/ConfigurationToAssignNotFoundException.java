package com.joblens.searchprocess.domain.exception;

import com.joblens.infrastructure.exception.ApplicationException;
import com.joblens.infrastructure.exception.ErrorCode;

/**
 * The configuration the user wants to assign does not exist or belongs to another search process.
 */
public class ConfigurationToAssignNotFoundException extends ApplicationException {
    public ConfigurationToAssignNotFoundException() {
        super(ErrorCode.CONFIGURATION_NOT_FOUND);
    }
}
