package dev.gustavofranco.portfolio.modules.faces.service;

import dev.gustavofranco.portfolio.modules.faces.config.FaceServiceProperties;
import dev.gustavofranco.portfolio.modules.faces.dto.response.FaceOperationResponse;
import dev.gustavofranco.portfolio.modules.faces.entity.*;
import dev.gustavofranco.portfolio.modules.faces.exception.FaceEnrollmentException;
import dev.gustavofranco.portfolio.modules.faces.mapper.FaceMapper;
import dev.gustavofranco.portfolio.modules.faces.repository.FaceOperationRepository;
import dev.gustavofranco.portfolio.modules.users.repository.UserRepository;
import dev.gustavofranco.portfolio.security.AccountDetailsService;
import dev.gustavofranco.portfolio.security.AccountPrincipal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FaceOperationService {
  private final FaceOperationRepository operations;
  private final FaceMapper mapper;
  private final FaceServiceProperties properties;
  private final AccountDetailsService accounts;
  private final UserRepository users;

  @Autowired
  public FaceOperationService(
      FaceOperationRepository operations,
      FaceMapper mapper,
      FaceServiceProperties properties,
      AccountDetailsService accounts,
      UserRepository users) {
    this.operations = operations;
    this.mapper = mapper;
    this.properties = properties;
    this.accounts = accounts;
    this.users = users;
  }

  @Transactional
  public FaceOperationResponse create(
      AccountPrincipal account, String contentType, byte[] photo, UUID requestKey) {
    // Serializa apenas a admissao da fila, nunca a chamada HTTP ao Python.
    operations.lockQueue();

    var existing = operations.findProjectedByUserIdAndRequestKey(account.getId(), requestKey);
    if (existing.isPresent()) {
      return mapper.toResponse(existing.get());
    }

    if (operations.existsByUserIdAndStatusIn(
        account.getId(),
        List.of(
            FaceProcessingStatus.PENDING,
            FaceProcessingStatus.PROCESSING,
            FaceProcessingStatus.UNKNOWN))) {
      throw new FaceEnrollmentException(
          HttpStatus.CONFLICT,
          "FACE_OPERATION_ACTIVE",
          "Ja existe uma operacao pendente ou com resultado a confirmar. Consulte o andamento.");
    }

    if (operations.countByStatus(FaceProcessingStatus.PENDING) >= properties.pendingLimit()) {
      throw new FaceEnrollmentException(
          HttpStatus.SERVICE_UNAVAILABLE,
          "FACE_QUEUE_FULL",
          "A fila de processamento esta cheia. Tente novamente mais tarde.");
    }

    var operation =
        new FaceProcessingOperation(
            account.getId(), requestKey, account.getName(), contentType, photo);
    return mapper.toResponse(operations.saveAndFlush(operation));
  }

  @PreAuthorize("hasAuthority('faces:register')")
  @Transactional(readOnly = true)
  public FaceOperationResponse find(AccountPrincipal account, UUID operationId) {
    return operations
        .findProjectedByIdAndUserId(operationId, account.getId())
        .map(mapper::toResponse)
        .orElseThrow(this::notFound);
  }

  @PreAuthorize("hasAuthority('faces:register')")
  @Transactional(readOnly = true)
  public FaceOperationResponse latest(AccountPrincipal account) {
    return operations
        .findFirstProjectedByUserIdOrderByCreatedAtDescIdDesc(account.getId())
        .map(mapper::toResponse)
        .orElseThrow(this::notFound);
  }

  @Transactional
  public Optional<FaceProcessingTask> findAndStartNextPendingOperation() {
    Instant now = Instant.now();
    operations.expireInterrupted(now);

    return operations
        .findNextPendingForUpdate()
        .map(operation -> {
          // Revalida a conta quando o trabalho sai da fila, sem reutilizar claims antigos.
          var account = accounts.loadById(operation.getUserId());
          if (!account.isEnabled() || !account.getPermissions().contains("faces:register")) {
            operation.finish(FaceProcessingStatus.FAILED, null, "FACE_PERMISSION_REVOKED");
            return null;
          }

          var deadline =
              now.plus(properties.connectTimeout()).plus(properties.readTimeout()).plusSeconds(30);
          operation.start(now, deadline);

          return new FaceProcessingTask(
              operation.getId(),
              operation.getUserId(),
              account.getName(),
              operation.getContentType(),
              operation.getPhoto());
        });
  }

  @Transactional
  public void complete(UUID operationId, String identifier) {
    operations
        .findById(operationId)
        .ifPresent(operation -> {
          if (operation.getStatus() == FaceProcessingStatus.PROCESSING
              || operation.getStatus() == FaceProcessingStatus.UNKNOWN) {
            operation.finish(FaceProcessingStatus.COMPLETED, identifier, null);
            users.findById(operation.getUserId()).orElseThrow().markFaceCollected();
          }
        });
  }

  @Transactional
  public void fail(UUID operationId, String code) {
    operations
        .findById(operationId)
        .ifPresent(operation -> {
          if (operation.getStatus() == FaceProcessingStatus.PROCESSING) {
            var status =
                "FACE_REJECTED".equals(code)
                    ? FaceProcessingStatus.FAILED
                    : FaceProcessingStatus.UNKNOWN;
            operation.finish(status, null, code);
          }
        });
  }

  private FaceEnrollmentException notFound() {
    return new FaceEnrollmentException(
        HttpStatus.NOT_FOUND, "FACE_OPERATION_NOT_FOUND", "Operacao nao encontrada.");
  }
}
