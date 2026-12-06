package com.rally.shared.exception;

public class NotFoundException extends RallyException {

    public NotFoundException(String message) {
        super(message, "NOT_FOUND");
    }
}
