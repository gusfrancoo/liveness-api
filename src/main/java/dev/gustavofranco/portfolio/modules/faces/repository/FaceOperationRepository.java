package dev.gustavofranco.portfolio.modules.faces.repository;

import dev.gustavofranco.portfolio.modules.faces.entity.FaceProcessingOperation;
import dev.gustavofranco.portfolio.modules.faces.entity.FaceProcessingStatus;
import java.time.Instant;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.*;

public interface FaceOperationRepository extends JpaRepository<FaceProcessingOperation, UUID> {
  Optional<FaceOperationView> findProjectedByIdAndUserId(UUID id, UUID userId);

  Optional<FaceOperationView> findProjectedByUserIdAndRequestKey(UUID userId, UUID requestKey);

  Optional<FaceOperationView> findFirstProjectedByUserIdOrderByCreatedAtDescIdDesc(UUID userId);

  boolean existsByUserIdAndStatusIn(UUID userId, Collection<FaceProcessingStatus> statuses);

  long countByStatus(FaceProcessingStatus status);

  @Query(
      value = "select cast(pg_advisory_xact_lock(hashtext('face-processing-queue')) as text)",
      nativeQuery = true)
  String lockQueue();

  @Query(
      value =
          "select * from face_processing_operations where status = 'PENDING' order by created_at, id limit 1 for update skip locked",
      nativeQuery = true)
  Optional<FaceProcessingOperation> findNextPendingForUpdate();

  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query(
      value =
          "update face_processing_operations set status = 'UNKNOWN', error_code = 'PROCESSING_INTERRUPTED', photo = null, finished_at = :now, updated_at = :now where status = 'PROCESSING' and processing_deadline < :now",
      nativeQuery = true)
  int expireInterrupted(Instant now);
}
