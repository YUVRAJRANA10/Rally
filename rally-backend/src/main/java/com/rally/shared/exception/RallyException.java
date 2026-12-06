package com.rally.shared.exception;

public abstract class RallyException extends RuntimeException {

    private final String errorCode;

    public RallyException(String message, String errorCode) {
        super(message);
        this.errorCode = errorCode;
    }

    public RallyException(String message, String errorCode, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
