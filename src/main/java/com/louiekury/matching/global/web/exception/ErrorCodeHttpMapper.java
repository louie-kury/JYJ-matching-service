package com.louiekury.matching.global.web.exception;

import com.louiekury.matching.shared.exception.ErrorCode;
import org.springframework.http.HttpStatus;

public final class ErrorCodeHttpMapper {

    private ErrorCodeHttpMapper() {
    }

    public static HttpStatus toStatus(ErrorCode code) {
        // 업무 오류 코드 추가 시 API 명세에 따라 상태를 명시적으로 매핑한다.
        throw new IllegalArgumentException("매핑되지 않은 업무 오류 코드: " + code);
    }
}
