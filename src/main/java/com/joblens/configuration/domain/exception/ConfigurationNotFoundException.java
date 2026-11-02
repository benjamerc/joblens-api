package com.joblens.configuration.domain.exception;

import com.joblens.infrastructure.exception.ApplicationException;
import com.joblens.infrastructure.exception.ErrorCode;

public class ConfigurationNotFoundException extends ApplicationException {
    public ConfigurationNotFoundException() {
        super(ErrorCode.CONFIGURATION_NOT_FOUND);
    }
}
