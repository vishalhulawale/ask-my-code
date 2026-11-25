package com.shopkart.api.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Contact;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI 3 metadata. The spec is served at /v3/api-docs and the Swagger UI at /swagger-ui.html.
 * Click "Authorize" in Swagger UI and paste the accessToken returned by /api/auth/login.
 */
@Configuration
@OpenAPIDefinition(info = @Info(
        title = "ShopKart API",
        version = "v1",
        description = "Products and orders API secured with JWT bearer tokens.",
        contact = @Contact(name = "ShopKart Team")))
@SecurityScheme(
        name = OpenApiConfig.BEARER_AUTH,
        type = SecuritySchemeType.HTTP,
        scheme = "bearer",
        bearerFormat = "JWT")
public class OpenApiConfig {

    /** Name referenced by @SecurityRequirement on protected endpoints. */
    public static final String BEARER_AUTH = "bearerAuth";
}
