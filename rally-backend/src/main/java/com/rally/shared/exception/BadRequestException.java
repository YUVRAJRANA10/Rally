package com.rally.shared.exception;

public class BadRequestException extends RallyException {

    public BadRequestException(String message) {
        super(message, "BAD_REQUEST");
    }
}
