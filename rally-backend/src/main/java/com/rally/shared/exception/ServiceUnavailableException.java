package com.rally.shared.exception;

public class ServiceUnavailableException extends RallyException {

    public ServiceUnavailableException(String message) {
        super(message, "SERVICE_UNAVAILABLE");
    }

    public ServiceUnavailableException(String message, String errorCode) {
        super(message, errorCode);
    }
}
