package com.joblens.searchprocess.domain.exception;

import com.joblens.infrastructure.exception.ApplicationException;
import com.joblens.infrastructure.exception.ErrorCode;

public class SearchProcessNotFoundException extends ApplicationException {
    public SearchProcessNotFoundException() {
        super(ErrorCode.SEARCH_PROCESS_NOT_FOUND);
    }
}
