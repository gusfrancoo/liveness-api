package dev.gustavofranco.portfolio.modules.auth.dto.response;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class LoginResponse {
  private final String tokenType;
  private final String accessToken;
  private final long expiresIn;
}
