package com.joblens.authentication.domain.exception;

public class RefreshTokenRevokedException extends RefreshTokenException {
    public RefreshTokenRevokedException() {
        super("Refresh token has been revoked");
    }
}
