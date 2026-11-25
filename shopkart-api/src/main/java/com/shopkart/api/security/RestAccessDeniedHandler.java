package com.shopkart.api.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.shopkart.api.util.JsonResponseWriter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;

/** Returns 403 JSON when an authenticated user is blocked by a URL rule in the filter chain. */
@Component
public class RestAccessDeniedHandler implements AccessDeniedHandler {

    private final ObjectMapper objectMapper;

    public RestAccessDeniedHandler(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
                       AccessDeniedException accessDeniedException) throws IOException {
        JsonResponseWriter.writeError(objectMapper, request, response, HttpStatus.FORBIDDEN,
                "You do not have permission to perform this action");
    }
}
