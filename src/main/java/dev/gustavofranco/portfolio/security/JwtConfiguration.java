package dev.gustavofranco.portfolio.security;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import java.io.IOException;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.converter.RsaKeyConverters;
import org.springframework.security.oauth2.core.*;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.*;

@Configuration
@EnableConfigurationProperties(JwtProperties.class)
public class JwtConfiguration {
  private final JwtProperties properties;

  @Autowired
  public JwtConfiguration(JwtProperties properties) {
    this.properties = properties;
  }

  @Bean
  RSAKey rsaKey() throws IOException {
    RSAPublicKey publicKey;
    RSAPrivateKey privateKey;
    try (var input = properties.publicKey().getInputStream()) {
      publicKey = RsaKeyConverters.x509().convert(input);
    }
    try (var input = properties.privateKey().getInputStream()) {
      privateKey = RsaKeyConverters.pkcs8().convert(input);
    }
    return new RSAKey.Builder(publicKey).privateKey(privateKey).build();
  }

  @Bean
  JwtEncoder jwtEncoder(RSAKey key) {
    return new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(key)));
  }

  @Bean
  JwtDecoder jwtDecoder(RSAKey key) throws com.nimbusds.jose.JOSEException {
    var decoder =
        NimbusJwtDecoder.withPublicKey(key.toRSAPublicKey())
            .signatureAlgorithm(SignatureAlgorithm.RS256)
            .build();
    OAuth2TokenValidator<Jwt> audience =
        jwt ->
            jwt.getAudience() != null && jwt.getAudience().contains(properties.audience())
                ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(
                    new OAuth2Error("invalid_token", "Audience invalida.", null));
    OAuth2TokenValidator<Jwt> expirationRequired =
        jwt ->
            jwt.getExpiresAt() != null
                ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(
                    new OAuth2Error("invalid_token", "Expiracao obrigatoria.", null));
    decoder.setJwtValidator(
        new DelegatingOAuth2TokenValidator<>(
            JwtValidators.createDefaultWithIssuer(properties.issuer()),
            audience,
            expirationRequired));
    return decoder;
  }
}
