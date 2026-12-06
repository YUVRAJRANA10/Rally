package com.rally.shared.exception;

public class ForbiddenException extends RallyException {

    public ForbiddenException(String message) {
        super(message, "FORBIDDEN");
    }
}
