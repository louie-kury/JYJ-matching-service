package com.louiekury.matching.shared.exception;

public enum ErrorCode {

    ;

    private final String message;

    ErrorCode(String message) {
        this.message = message;
    }

    public String getMessage() {
        return message;
    }
}
