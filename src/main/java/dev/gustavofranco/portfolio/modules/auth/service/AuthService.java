package dev.gustavofranco.portfolio.modules.auth.service;

import dev.gustavofranco.portfolio.modules.auth.dto.request.LoginRequest;
import dev.gustavofranco.portfolio.modules.auth.dto.response.LoginResponse;
import dev.gustavofranco.portfolio.security.*;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.*;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;

@Service
public class AuthService {
  private final AuthenticationManager authentication;
  private final JwtEncoder encoder;
  private final JwtProperties properties;

  @Autowired
  public AuthService(
      AuthenticationManager authentication, JwtEncoder encoder, JwtProperties properties) {
    this.authentication = authentication;
    this.encoder = encoder;
    this.properties = properties;
  }

  public LoginResponse login(LoginRequest request) {
    if (request.getPassword().getBytes(StandardCharsets.UTF_8).length > 72) {
      throw new BadCredentialsException("Credenciais invalidas.");
    }
    var result =
        authentication.authenticate(
            UsernamePasswordAuthenticationToken.unauthenticated(
                request.getEmail(), request.getPassword()));
    var account = (AccountPrincipal) result.getPrincipal();
    var now = Instant.now();
    var claims =
        JwtClaimsSet.builder()
            .issuer(properties.issuer())
            .subject(account.getId().toString())
            .audience(List.of(properties.audience()))
            .issuedAt(now)
            .expiresAt(now.plus(properties.ttl()))
            .build();
    var header = JwsHeader.with(SignatureAlgorithm.RS256).build();
    String token = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    return new LoginResponse("Bearer", token, properties.ttl().toSeconds());
  }
}
