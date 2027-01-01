package com.larkfield.gatekeeper.exception;

import static com.larkfield.gatekeeper.constant.GatekeeperConstants.INTERNAL_ERROR;
import static com.larkfield.gatekeeper.constant.GatekeeperConstants.INTERNAL_ERROR_MESSAGE;
import static com.larkfield.gatekeeper.constant.GatekeeperConstants.INVALID_REQUEST;
import static com.larkfield.gatekeeper.constant.GatekeeperConstants.INVALID_REQUEST_MESSAGE;

import com.larkfield.gatekeeper.dto.ApiError;
import com.larkfield.gatekeeper.dto.ApiResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

// Returns the same { success, data, error } envelope for every failure.
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiResponse<Void>> handleUnreadableBody(HttpMessageNotReadableException exception) {
        return ResponseEntity.badRequest()
                .body(ApiResponse.fail(new ApiError(INVALID_REQUEST, INVALID_REQUEST_MESSAGE)));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleUnexpected(Exception exception) {
        log.error("Unhandled exception", exception);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ApiResponse.fail(new ApiError(INTERNAL_ERROR, INTERNAL_ERROR_MESSAGE)));
    }
}
