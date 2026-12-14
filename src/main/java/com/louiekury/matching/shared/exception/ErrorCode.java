package com.louiekury.matching.shared.exception;

public enum ErrorCode {

    VALIDATION_ERROR("요청 값이 올바르지 않습니다."),
    AUTHENTICATION_REQUIRED("인증이 필요합니다."),
    NOT_FOUND("반려동물을 찾을 수 없습니다."),
    UPSTREAM_UNAVAILABLE("필요한 외부 서비스를 사용할 수 없습니다."),
    IDEMPOTENCY_CONFLICT("동일한 요청 키가 다른 입력에 사용되었습니다."),
    STATE_CONFLICT("현재 상태에서는 요청을 처리할 수 없습니다.");

    private final String message;

    ErrorCode(String message) {
        this.message = message;
    }

    public String getMessage() {
        return message;
    }
}
