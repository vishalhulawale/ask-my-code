package com.shopkart.api.util;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.shopkart.api.dto.common.ApiError;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Writes an {@link ApiError} straight to the servlet response. Used by security handlers,
 * which run before Spring MVC and therefore cannot use @RestControllerAdvice.
 */
public final class JsonResponseWriter {

    private JsonResponseWriter() {
    }

    public static void writeError(ObjectMapper objectMapper, HttpServletRequest request,
                                  HttpServletResponse response, HttpStatus status, String message) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        objectMapper.writeValue(response.getOutputStream(), ApiError.of(status, message, request.getRequestURI()));
    }
}
