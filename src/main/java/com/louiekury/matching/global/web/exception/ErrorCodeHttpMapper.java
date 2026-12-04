package com.louiekury.matching.global.web.exception;

import com.louiekury.matching.shared.exception.ErrorCode;
import org.springframework.http.HttpStatus;

public final class ErrorCodeHttpMapper {

    private ErrorCodeHttpMapper() {
    }

    public static HttpStatus toStatus(ErrorCode code) {
        return switch (code) {
            case STATE_CONFLICT -> HttpStatus.CONFLICT;
        };
    }
}
