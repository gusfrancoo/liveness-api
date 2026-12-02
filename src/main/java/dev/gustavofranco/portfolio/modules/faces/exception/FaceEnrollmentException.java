package dev.gustavofranco.portfolio.modules.faces.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public class FaceEnrollmentException extends RuntimeException {
  private final HttpStatus status;
  private final String code;

  public FaceEnrollmentException(HttpStatus status, String code, String message) {
    super(message);
    this.status = status;
    this.code = code;
  }
}
