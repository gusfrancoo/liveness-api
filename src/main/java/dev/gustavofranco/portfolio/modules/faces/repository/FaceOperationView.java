package dev.gustavofranco.portfolio.modules.faces.repository;

import dev.gustavofranco.portfolio.modules.faces.entity.FaceProcessingStatus;
import java.time.Instant;
import java.util.UUID;

// Projecao sem a foto: consultas de status nao carregam o payload binario.
public interface FaceOperationView {
  UUID getId();

  FaceProcessingStatus getStatus();

  String getIdentifier();

  String getErrorCode();

  Instant getCreatedAt();

  Instant getUpdatedAt();

  Instant getStartedAt();

  Instant getFinishedAt();
}
