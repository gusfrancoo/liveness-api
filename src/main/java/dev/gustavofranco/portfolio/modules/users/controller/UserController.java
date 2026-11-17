package dev.gustavofranco.portfolio.modules.users.controller;

import dev.gustavofranco.portfolio.common.response.ApiErrorResponse;
import dev.gustavofranco.portfolio.modules.users.dto.response.UserResponse;
import dev.gustavofranco.portfolio.modules.users.service.UserService;
import dev.gustavofranco.portfolio.security.AccountPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/users")
public class UserController {
  private final UserService service;

  @Autowired
  public UserController(UserService service) {
    this.service = service;
  }

  @GetMapping("/me")
  @Operation(summary = "Consultar a propria conta", description = "Exige a permissao account:read.")
  @ApiResponse(responseCode = "200", description = "Conta autenticada")
  @ApiResponse(
      responseCode = "401",
      description = "Autenticacao invalida",
      content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  @ApiResponse(
      responseCode = "403",
      description = "Permissao ausente",
      content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  public UserResponse me(
      @Parameter(hidden = true) @AuthenticationPrincipal AccountPrincipal account) {
    return service.me(account);
  }
}
