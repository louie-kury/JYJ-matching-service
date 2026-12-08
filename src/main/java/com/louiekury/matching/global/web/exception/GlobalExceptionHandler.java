package com.louiekury.matching.global.web.exception;

import com.louiekury.matching.request.application.exception.IdempotencyConflictException;

import com.louiekury.matching.global.web.response.ApiResponse;
import com.louiekury.matching.shared.exception.ErrorCode;
import com.louiekury.matching.shared.exception.BusinessException;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ApiResponse<Void>> handleBusinessException(BusinessException exception) {
        var code = exception.getErrorCode();
        HttpStatus status = ErrorCodeHttpMapper.toStatus(code);
        if (status.is5xxServerError()) {
            log.error("업무 요청 처리 중 서버 오류가 발생했습니다.", exception);
        }
        return ResponseEntity.status(status)
            .body(ApiResponse.error(code.name(),
                status.is5xxServerError() ? code.getMessage() : exception.getMessage()));
    }

    @ExceptionHandler(IdempotencyConflictException.class)
    public ResponseEntity<ApiResponse<Void>> handleIdempotencyConflict() {
        return ResponseEntity.status(HttpStatus.CONFLICT)
            .body(ApiResponse.error(ErrorCode.IDEMPOTENCY_CONFLICT.name(), ErrorCode.IDEMPOTENCY_CONFLICT.getMessage()));
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiResponse<Void>> handleValidation() {
        return ResponseEntity.badRequest()
            .body(errorBody(WebErrorCode.VALIDATION_ERROR));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleUnexpectedException(Exception exception) {
        if (exception instanceof ErrorResponse error) {
            if (error.getStatusCode().is5xxServerError()) {
                log.error("요청 처리 중 서버 오류가 발생했습니다.", exception);
            }
            return ResponseEntity.status(error.getStatusCode())
                .headers(error.getHeaders())
                .body(requestErrorBody(error.getStatusCode()));
        }
        log.error("요청 처리 중 예상하지 못한 예외가 발생했습니다.", exception);
        return ResponseEntity.internalServerError()
            .body(errorBody(WebErrorCode.INTERNAL_SERVER_ERROR));
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception exception, Object body, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        if (status.is5xxServerError()) {
            log.error("요청 처리 중 서버 오류가 발생했습니다.", exception);
        }
        return super.handleExceptionInternal(exception, requestErrorBody(status), headers, status, request);
    }

    private ApiResponse<Void> requestErrorBody(HttpStatusCode status) {
        if (status.is5xxServerError()) {
            return errorBody(WebErrorCode.INTERNAL_SERVER_ERROR);
        }
        return switch (status.value()) {
            case 400 -> errorBody(WebErrorCode.VALIDATION_ERROR);
            case 404 -> errorBody(WebErrorCode.NOT_FOUND);
            case 405 -> errorBody(WebErrorCode.METHOD_NOT_ALLOWED);
            default -> status instanceof HttpStatus standard
                ? ApiResponse.error(standard.name(), standard.getReasonPhrase())
                : ApiResponse.error("HTTP_" + status.value(), "요청을 처리할 수 없습니다.");
        };
    }

    private ApiResponse<Void> errorBody(WebErrorCode code) {
        return ApiResponse.error(code.name(), code.getMessage());
    }
}
