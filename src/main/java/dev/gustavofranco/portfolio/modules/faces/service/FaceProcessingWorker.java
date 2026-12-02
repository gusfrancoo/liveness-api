package dev.gustavofranco.portfolio.modules.faces.service;

import dev.gustavofranco.portfolio.modules.faces.client.FaceProcessingClient;
import dev.gustavofranco.portfolio.modules.faces.exception.FaceEnrollmentException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class FaceProcessingWorker {
  private final FaceOperationService operations;
  private final FaceProcessingClient client;

  @Autowired
  public FaceProcessingWorker(FaceOperationService operations, FaceProcessingClient client) {
    this.operations = operations;
    this.client = client;
  }

  @Scheduled(
      fixedDelayString = "${app.faces.worker-delay:1s}",
      initialDelayString = "${app.faces.worker-initial-delay:1s}",
      scheduler = "faceProcessingScheduler")
  public void processNext() {
    operations.findAndStartNextPendingOperation().ifPresent(this::process);
  }

  private void process(FaceProcessingTask task) {
    try {
      var response =
          client.send(
              task.photo(),
              MediaType.parseMediaType(task.contentType()),
              task.userId().toString(),
              task.userName());
      operations.complete(task.operationId(), response.result().identifier());
    } catch (FaceEnrollmentException ex) {
      operations.fail(task.operationId(), ex.getCode());
    } catch (Exception ex) {
      log.error("Falha no processamento facial da operacao {}", task.operationId(), ex);
      operations.fail(task.operationId(), "FACE_PROCESSING_ERROR");
    }
  }
}
