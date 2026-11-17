package dev.gustavofranco.portfolio.common.exception;

import dev.gustavofranco.portfolio.common.response.ApiErrorResponse;
import dev.gustavofranco.portfolio.common.response.FieldErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.List;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class ApiErrorFactory {
  public ApiErrorResponse create(
      HttpStatus status,
      String code,
      String message,
      HttpServletRequest request,
      List<FieldErrorResponse> errors) {
    return new ApiErrorResponse(
        Instant.now(),
        status.value(),
        code,
        message,
        request.getRequestURI(),
        MDC.get("traceId"),
        errors);
  }
}
