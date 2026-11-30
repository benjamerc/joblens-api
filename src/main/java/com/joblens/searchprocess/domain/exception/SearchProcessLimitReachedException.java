package com.joblens.searchprocess.domain.exception;

import com.joblens.infrastructure.exception.ApplicationException;
import com.joblens.infrastructure.exception.ErrorCode;

public class SearchProcessLimitReachedException extends ApplicationException {
    public SearchProcessLimitReachedException() {
        super(ErrorCode.SEARCH_PROCESS_LIMIT_REACHED);
    }
}
