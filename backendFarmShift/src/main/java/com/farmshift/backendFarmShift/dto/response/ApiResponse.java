package com.farmshift.backendFarmShift.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Generic API envelope used by every endpoint.
 *
 * <pre>
 * Success: { "success": true,  "message": "...", "data": {...} }
 * Error:   { "success": false, "message": "...", "data": null  }
 * </pre>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ApiResponse<T> {

    private boolean success;
    private String message;
    /** Optional SYSTEM_MESSAGES code (e.g. MSG47) so clients can show bilingual text. */
    private String errorCode;
    private T data;

    public String getMessage() {
        return com.farmshift.backendFarmShift.exception.PublicMessages.vietnamese(message,
                success ? "Thao tác thành công." : com.farmshift.backendFarmShift.exception.PublicMessages.FALLBACK);
    }

    public String getErrorCode() {
        return errorCode != null ? errorCode : success ? null
                : com.farmshift.backendFarmShift.exception.PublicMessages.codeIn(message);
    }

    public static <T> ApiResponse<T> success(String message, T data) {
        return ApiResponse.<T>builder()
                .success(true)
                .message(message)
                .data(data)
                .build();
    }

    public static <T> ApiResponse<T> success(String message) {
        return ApiResponse.<T>builder()
                .success(true)
                .message(message)
                .build();
    }

    public static <T> ApiResponse<T> error(String message) {
        return ApiResponse.<T>builder()
                .success(false)
                .message(message)
                .build();
    }

    public static <T> ApiResponse<T> error(String message, T data) {
        return ApiResponse.<T>builder()
                .success(false)
                .message(message)
                .data(data)
                .build();
    }

    public static <T> ApiResponse<T> errorWithCode(String message, String errorCode, T data) {
        return ApiResponse.<T>builder()
                .success(false)
                .message(message)
                .errorCode(errorCode)
                .data(data)
                .build();
    }
}
