package com.louiekury.matching.global.web.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.Objects;

@JsonInclude(JsonInclude.Include.NON_NULL)
public class ApiResponse<T> {

    private final String code;
    private final String message;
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
