package com.api.eligibility.exception;

import com.api.eligibility.model.response.EligibilityResponse;
import com.api.eligibility.model.response.EligibilityResponse.EligibilityStatus;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.Instant;

/**
 * Global exception handler — maps domain exceptions to structured API responses.
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(JourneyNotFoundException.class)
    public ResponseEntity<EligibilityResponse> handleJourneyNotFound(JourneyNotFoundException ex) {
        log.warn("Journey not found: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(errorResponse("JOURNEY_NOT_FOUND", ex.getMessage()));
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<EligibilityResponse> handleValidation(ConstraintViolationException ex) {
        log.warn("Validation failure: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(errorResponse("VALIDATION_ERROR", ex.getMessage()));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<EligibilityResponse> handleGeneric(Exception ex) {
        log.error("Unexpected error: {}", ex.getMessage(), ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(errorResponse("INTERNAL_ERROR",
                        "An unexpected error occurred. Please try again or contact support."));
    }

    private EligibilityResponse errorResponse(String code, String message) {
        return EligibilityResponse.builder()
                .status(EligibilityStatus.ERROR)
                .checkedAt(Instant.now())
                .error(EligibilityResponse.ErrorDetail.builder()
                        .code(code)
                        .message(message)
                        .build())
                .build();
    }
}
