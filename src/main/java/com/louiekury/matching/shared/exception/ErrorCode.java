package com.louiekury.matching.shared.exception;

public enum ErrorCode {

    STATE_CONFLICT("현재 상태에서는 요청을 처리할 수 없습니다.");

    private final String message;

    ErrorCode(String message) {
        this.message = message;
    }

    public String getMessage() {
        return message;
    }
}
