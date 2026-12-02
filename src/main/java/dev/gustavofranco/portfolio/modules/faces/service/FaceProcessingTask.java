package dev.gustavofranco.portfolio.modules.faces.service;

import java.util.UUID;

public record FaceProcessingTask(
    UUID operationId, UUID userId, String userName, String contentType, byte[] photo) {}
