package com.example.energier.server.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/** Stable, non-verbose API errors. Never echo rejected values or internal exception text. */
@RestControllerAdvice
public class ApiExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, Object>> handleResponseStatus(ResponseStatusException exception) {
        int statusCode = exception.getStatusCode().value();
        HttpStatus status = HttpStatus.resolve(statusCode);
        String reason = exception.getReason();
        if (statusCode == HttpStatus.NOT_FOUND.value()) reason = "Resource not found";
        return body(exception.getStatusCode(), status, reason != null ? reason : "Request failed");
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> handleValidation(MethodArgumentNotValidException exception) {
        Map<String, String> fields = new LinkedHashMap<>();
        for (FieldError error : exception.getBindingResult().getFieldErrors()) {
            fields.putIfAbsent(error.getField(), error.getDefaultMessage());
        }
        Map<String, Object> result = response(HttpStatus.BAD_REQUEST, "Validation failed");
        result.put("fields", fields);
        return ResponseEntity.badRequest().body(result);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<Map<String, Object>> handleConstraint(ConstraintViolationException exception) {
        return body(HttpStatus.BAD_REQUEST, HttpStatus.BAD_REQUEST, "Validation failed");
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Map<String, Object>> handleTypeMismatch(MethodArgumentTypeMismatchException exception) {
        return body(HttpStatus.BAD_REQUEST, HttpStatus.BAD_REQUEST, "Invalid request parameter");
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, Object>> handleUnreadable(HttpMessageNotReadableException exception) {
        log.warn("Unreadable request body: {}", exception.getMostSpecificCause().getClass().getSimpleName());
        Throwable cause = exception.getCause();
        while (cause != null) {
            if (cause instanceof ResponseStatusException statusException) {
                return handleResponseStatus(statusException);
            }
            cause = cause.getCause();
        }
        return body(HttpStatus.BAD_REQUEST, HttpStatus.BAD_REQUEST, "Invalid request body");
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Map<String, Object>> handleIntegrity(DataIntegrityViolationException exception) {
        log.warn("Database constraint violation");
        return body(HttpStatus.CONFLICT, HttpStatus.CONFLICT, "Request conflicts with existing data");
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleUnexpected(Exception exception) {
        log.error("Unhandled request failure: {}", exception.getClass().getSimpleName());
        return body(HttpStatus.INTERNAL_SERVER_ERROR, HttpStatus.INTERNAL_SERVER_ERROR, "Internal server error");
    }

    private static ResponseEntity<Map<String, Object>> body(HttpStatus status, HttpStatus resolved, String message) {
        return ResponseEntity.status(status).body(response(status, message));
    }

    private static ResponseEntity<Map<String, Object>> body(org.springframework.http.HttpStatusCode statusCode,
                                                             HttpStatus status, String message) {
        return ResponseEntity.status(statusCode).body(response(statusCode, message));
    }

    private static Map<String, Object> response(org.springframework.http.HttpStatusCode statusCode, String message) {
        HttpStatus status = HttpStatus.resolve(statusCode.value());
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("timestamp", Instant.now());
        body.put("status", statusCode.value());
        body.put("error", status != null ? status.getReasonPhrase() : "Error");
        body.put("message", message);
        return body;
    }
}
