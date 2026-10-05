package com.joblens.authentication.domain.exception;

public class RefreshTokenExpiredException extends RefreshTokenException {
    public RefreshTokenExpiredException() {
        super("Refresh token has expired");
    }
}
