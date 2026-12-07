package com.rally.auth.service;

import org.springframework.security.core.AuthenticationException;

public class RefreshTokenReuseException extends AuthenticationException {

    public RefreshTokenReuseException(String message) {
        super(message);
    }
}
