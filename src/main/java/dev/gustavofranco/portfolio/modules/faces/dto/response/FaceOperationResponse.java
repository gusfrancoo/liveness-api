package dev.gustavofranco.portfolio.modules.faces.dto.response;

import dev.gustavofranco.portfolio.modules.faces.entity.FaceProcessingStatus;
import java.time.Instant;
import java.util.UUID;

public record FaceOperationResponse(
    UUID operationId,
    FaceProcessingStatus status,
    String identifier,
    String errorCode,
    Instant createdAt,
    Instant updatedAt,
    Instant startedAt,
    Instant finishedAt) {}
