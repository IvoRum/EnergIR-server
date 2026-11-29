package com.example.energier.server.config;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Returns the reason of a {@link ResponseStatusException} in the JSON body.
 *
 * <p>Spring Boot 3 hides {@code message} from the default error response, so
 * validation errors such as "unit must be one of: cubic_meters" reached the
 * UI as only "Bad Request". The web client shows the server message when it is
 * present, so expose our own reasons without leaking arbitrary exception
 * messages.</p>
 */
@RestControllerAdvice
public class ApiExceptionHandler {

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, Object>> handleResponseStatus(
            ResponseStatusException exception,
            HttpServletRequest request
    ) {
        int statusCode = exception.getStatusCode().value();
        HttpStatus status = HttpStatus.resolve(statusCode);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("timestamp", Instant.now());
        body.put("status", statusCode);
        body.put("error", status != null ? status.getReasonPhrase() : "Error");
        body.put("message", exception.getReason() != null ? exception.getReason() : "Request failed");
        body.put("path", request.getRequestURI());

        return ResponseEntity.status(exception.getStatusCode()).body(body);
    }
}
