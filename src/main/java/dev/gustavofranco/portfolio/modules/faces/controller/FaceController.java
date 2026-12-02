package dev.gustavofranco.portfolio.modules.faces.controller;

import dev.gustavofranco.portfolio.modules.faces.dto.response.FaceEnrollmentResponse;
import dev.gustavofranco.portfolio.modules.faces.service.FaceEnrollmentService;
import dev.gustavofranco.portfolio.security.AccountPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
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
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(
      summary = "Cadastrar a propria face",
      description = "Foto JPEG/PNG ate 5 MB. Exige faces:register. Nao realiza prova de vida.")
  public FaceEnrollmentResponse save(
      @Parameter(hidden = true) @AuthenticationPrincipal AccountPrincipal account,
      @RequestPart("selfie") MultipartFile selfie) {
    return service.save(account, selfie);
  }
}
