package dev.gustavofranco.portfolio.modules.faces.entity;

import dev.gustavofranco.portfolio.common.persistence.AuditedEntity;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "face_processing_operations")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FaceProcessingOperation extends AuditedEntity {
  @Column(nullable = false)
  private UUID userId;

  @Column(nullable = false)
  private UUID requestKey;

  @Column(nullable = false, length = 150)
  private String userName;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private FaceProcessingStatus status = FaceProcessingStatus.PENDING;

  @Column(nullable = false, length = 30)
  private String contentType;

  @Column(columnDefinition = "bytea")
  private byte[] photo;

  @Column(length = 250)
  private String identifier;

  @Column(length = 80)
  private String errorCode;

  private Instant startedAt;
  private Instant finishedAt;
  private Instant processingDeadline;

  public FaceProcessingOperation(
      UUID userId, UUID requestKey, String userName, String contentType, byte[] photo) {
    this.userId = userId;
    this.requestKey = requestKey;
    this.userName = userName;
    this.contentType = contentType;
    this.photo = photo;
  }

  public void start(Instant now, Instant deadline) {
    status = FaceProcessingStatus.PROCESSING;
    startedAt = now;
    processingDeadline = deadline;
  }

  public void finish(FaceProcessingStatus result, String identifier, String errorCode) {
    this.status = result;
    this.identifier = identifier;
    this.errorCode = errorCode;
    this.finishedAt = Instant.now();
    this.photo = null;
  }
}
