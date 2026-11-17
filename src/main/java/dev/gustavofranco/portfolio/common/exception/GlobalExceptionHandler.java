package dev.gustavofranco.portfolio.common.exception;

import dev.gustavofranco.portfolio.common.response.*;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {
  private final ApiErrorFactory errors;

  @Autowired
  public GlobalExceptionHandler(ApiErrorFactory errors) {
    this.errors = errors;
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  ResponseEntity<ApiErrorResponse> validation(
      MethodArgumentNotValidException ex, HttpServletRequest request) {
    var fields =
        ex.getBindingResult().getFieldErrors().stream()
            .map(error -> new FieldErrorResponse(error.getField(), error.getDefaultMessage()))
            .toList();
    return ResponseEntity.badRequest()
        .body(
            errors.create(
                HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Dados invalidos.", request, fields));
  }

  @ExceptionHandler(HttpMessageNotReadableException.class)
  ResponseEntity<ApiErrorResponse> malformed(HttpServletRequest request) {
    return response(
        HttpStatus.BAD_REQUEST, "INVALID_REQUEST", "Corpo da requisicao invalido.", request);
  }

  @ExceptionHandler(AuthenticationException.class)
  ResponseEntity<ApiErrorResponse> authentication(HttpServletRequest request) {
    return response(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Credenciais invalidas.", request);
  }

  @ExceptionHandler(AccessDeniedException.class)
  ResponseEntity<ApiErrorResponse> forbidden(HttpServletRequest request) {
    return response(HttpStatus.FORBIDDEN, "FORBIDDEN", "Acesso nao autorizado.", request);
  }

  @ExceptionHandler(DataIntegrityViolationException.class)
  ResponseEntity<ApiErrorResponse> conflict(HttpServletRequest request) {
    return response(
        HttpStatus.CONFLICT,
        "DATA_CONFLICT",
        "A operacao conflita com um registro existente.",
        request);
  }

  @ExceptionHandler(Exception.class)
  ResponseEntity<ApiErrorResponse> unexpected(Exception ex, HttpServletRequest request) {
    log.error("Falha inesperada na requisicao", ex);
    return response(
        HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "Erro interno no servidor.", request);
  }

  private ResponseEntity<ApiErrorResponse> response(
      HttpStatus status, String code, String message, HttpServletRequest request) {
    return ResponseEntity.status(status)
        .body(errors.create(status, code, message, request, List.of()));
  }
}
