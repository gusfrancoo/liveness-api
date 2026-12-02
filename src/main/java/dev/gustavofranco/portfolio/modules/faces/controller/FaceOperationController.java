package dev.gustavofranco.portfolio.modules.faces.controller;

import dev.gustavofranco.portfolio.modules.faces.dto.response.FaceOperationResponse;
import dev.gustavofranco.portfolio.modules.faces.service.FaceOperationService;
import dev.gustavofranco.portfolio.security.AccountPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/users/me/face/operations")
public class FaceOperationController {

  private final FaceOperationService operations;

  @Autowired
  public FaceOperationController(FaceOperationService operations) {
    this.operations = operations;
  }

  @GetMapping("/latest")
  @Operation(summary = "Consultar a ultima operacao facial da propria conta")
  public FaceOperationResponse latest(
      @Parameter(hidden = true) @AuthenticationPrincipal AccountPrincipal account) {
    return operations.latest(account);
  }

  @GetMapping("/{operationId}")
  @Operation(summary = "Consultar uma operacao facial da propria conta")
  public FaceOperationResponse find(
      @Parameter(hidden = true) @AuthenticationPrincipal AccountPrincipal account,
      @PathVariable UUID operationId) {
    return operations.find(account, operationId);
  }
}
