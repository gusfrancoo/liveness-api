package dev.gustavofranco.portfolio.security;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app.security")
public record SecurityProperties(List<String> allowedOrigins) {}
