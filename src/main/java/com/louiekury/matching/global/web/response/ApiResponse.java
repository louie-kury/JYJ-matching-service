package com.louiekury.matching.global.web.response;

import io.swagger.v3.oas.annotations.media.Schema;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.Objects;

@JsonInclude(JsonInclude.Include.NON_NULL)
public class ApiResponse<T> {

    @Schema(description = "오류 코드. 성공 시 생략됩니다")
    private final String code;
    @Schema(description = "오류 설명. 성공 시 생략됩니다")
    private final String message;
    @Schema(description = "성공 응답 데이터. 오류 시 생략됩니다")
    private final T data;

    private ApiResponse(String code, String message, T data) {
        this.code = code;
        this.message = message;
        this.data = data;
    }

    public static <T> ApiResponse<T> success(T data) {
        return new ApiResponse<>(null, null, Objects.requireNonNull(data, "data"));
    }

    public static ApiResponse<Void> error(String code, String message) {
        return new ApiResponse<>(
            Objects.requireNonNull(code, "code"), Objects.requireNonNull(message, "message"), null
        );
    }

    public String getCode() {
        return code;
    }

    public String getMessage() {
        return message;
    }

    public T getData() {
        return data;
    }
}
