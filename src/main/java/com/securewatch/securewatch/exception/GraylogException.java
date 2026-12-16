package com.securewatch.securewatch.exception;

public class GraylogException extends RuntimeException {

    public GraylogException(String message) {
        super(message);
    }

    public GraylogException(String message, Throwable cause) {
        super(message, cause);
    }
}
