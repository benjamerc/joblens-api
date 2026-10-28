package com.joblens.searchprocess.domain.exception;

import com.joblens.infrastructure.exception.ApplicationException;
import com.joblens.infrastructure.exception.ErrorCode;

/**
 * The CV the user wants to assign does not exist or belongs to another user.
 */
public class CvToAssignNotFoundException extends ApplicationException {
    public CvToAssignNotFoundException() {
        super(ErrorCode.CV_NOT_FOUND);
    }
}
