package dev.gustavofranco.portfolio.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app.bootstrap")
public record BootstrapProperties(boolean enabled, String name, String email, String password) {}
