package dev.gustavofranco.portfolio.modules.faces.config;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.net.URI;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("app.faces")
public record FaceServiceProperties(
    @NotNull URI baseUrl,
    @NotBlank String enterpriseId,
    @NotNull Duration connectTimeout,
    @NotNull Duration readTimeout,
    @Min(1) int pendingLimit) {}
