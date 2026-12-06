package com.rally.shared.exception;

public class ConflictException extends RallyException {

    public ConflictException(String message) {
        super(message, "CONFLICT");
    }
}
