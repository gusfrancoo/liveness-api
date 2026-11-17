package dev.gustavofranco.portfolio.modules.auth.controller;

import dev.gustavofranco.portfolio.common.response.ApiErrorResponse;
import dev.gustavofranco.portfolio.modules.auth.dto.request.LoginRequest;
import dev.gustavofranco.portfolio.modules.auth.dto.response.LoginResponse;
import dev.gustavofranco.portfolio.modules.auth.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
  private final AuthService service;

  @Autowired
  public AuthController(AuthService service) {
    this.service = service;
  }

  @PostMapping("/login")
  @SecurityRequirements
  @Operation(summary = "Autenticar por email e senha")
  @ApiResponse(responseCode = "200", description = "JWT emitido")
  @ApiResponse(
      responseCode = "400",
      description = "Dados invalidos",
      content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  @ApiResponse(
      responseCode = "401",
      description = "Credenciais invalidas",
      content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  public LoginResponse login(@Valid @RequestBody LoginRequest request) {
    return service.login(request);
  }
}
