package dev.gustavofranco.portfolio.modules.faces.controller;

import dev.gustavofranco.portfolio.modules.faces.dto.response.FaceOperationResponse;
import dev.gustavofranco.portfolio.modules.faces.service.FaceEnrollmentService;
import dev.gustavofranco.portfolio.security.AccountPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import java.net.URI;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/users/me/face")
public class FaceController {

  private final FaceEnrollmentService service;

  @Autowired
  public FaceController(FaceEnrollmentService service) {
    this.service = service;
  }

  @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @Operation(
      summary = "Cadastrar a propria face",
      description = "Foto JPEG/PNG ate 5 MB. Exige faces:register. Nao realiza prova de vida.")
  public ResponseEntity<FaceOperationResponse> save(
      @Parameter(hidden = true) @AuthenticationPrincipal AccountPrincipal account,
      @RequestPart("selfie") MultipartFile selfie,
      @RequestHeader(value = "Idempotency-Key", required = false) UUID requestKey) {
    var operation = service.save(account, selfie, requestKey);
    var location = URI.create("/api/v1/users/me/face/operations/" + operation.operationId());
    return ResponseEntity.accepted().location(location).header("Retry-After", "5").body(operation);
  }
}
