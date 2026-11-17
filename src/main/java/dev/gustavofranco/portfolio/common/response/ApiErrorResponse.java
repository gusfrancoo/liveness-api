package dev.gustavofranco.portfolio.common.response;

import java.time.Instant;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class ApiErrorResponse {
  private final Instant timestamp;
  private final int status;
  private final String code;
  private final String message;
  private final String path;
  private final String traceId;
  private final List<FieldErrorResponse> errors;
}
