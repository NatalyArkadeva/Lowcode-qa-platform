package ru.nataly.lowcode_qa_platform.config

import io.swagger.v3.oas.annotations.OpenAPIDefinition
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.security.SecurityScheme
import io.swagger.v3.oas.annotations.info.Info
import org.springframework.context.annotation.Configuration

@Configuration
@OpenAPIDefinition(
    info = Info(
        title = "Low-Code QA Platform API",
        version = "1.0.0",
        description = "REST API платформы автоматизации интеграционного тестирования API и БД"
    ),
    security = [SecurityRequirement(name = "basicAuth")]
)
@SecurityScheme(
    name = "basicAuth",
    type = SecuritySchemeType.HTTP,
    scheme = "basic"
)
class OpenApiConfig