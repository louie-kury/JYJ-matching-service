package com.louiekury.matching.request.adapter.in.web;

import com.louiekury.matching.global.web.exception.ErrorCodeHttpMapper;
import com.louiekury.matching.global.web.response.ApiResponse;
import com.louiekury.matching.shared.exception.BusinessException;
import com.louiekury.matching.shared.exception.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice(assignableTypes = MatchingStatusStreamController.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class MatchingStatusStreamExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(MatchingStatusStreamExceptionHandler.class);

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ApiResponse<Void>> businessError(BusinessException exception) {
        HttpStatus status = ErrorCodeHttpMapper.toStatus(exception.getErrorCode());
        if (status.is5xxServerError()) log.error("Unable to open matching status stream", exception);
        String message = status.is5xxServerError() ? exception.getErrorCode().getMessage() : exception.getMessage();
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_JSON)
            .body(ApiResponse.error(exception.getErrorCode().name(), message));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiResponse<Void>> invalidRequest() {
        return ResponseEntity.badRequest().contentType(MediaType.APPLICATION_JSON)
            .body(ApiResponse.error(ErrorCode.VALIDATION_ERROR.name(), ErrorCode.VALIDATION_ERROR.getMessage()));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> unexpectedError(Exception exception) {
        log.error("Unable to open matching status stream", exception);
        return ResponseEntity.internalServerError().contentType(MediaType.APPLICATION_JSON)
            .body(ApiResponse.error("INTERNAL_SERVER_ERROR", "요청을 처리할 수 없습니다."));
    }

}
