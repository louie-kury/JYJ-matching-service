package com.louiekury.matching.global.web.exception;

public enum WebErrorCode {

    VALIDATION_ERROR("요청 값이 올바르지 않습니다."),
    NOT_FOUND("대상을 찾을 수 없습니다."),
    METHOD_NOT_ALLOWED("지원하지 않는 요청 방식입니다."),
    INTERNAL_SERVER_ERROR("서버 내부 오류가 발생했습니다.");

    private final String message;

    WebErrorCode(String message) {
        this.message = message;
    }

    public String getMessage() {
        return message;
    }
}
