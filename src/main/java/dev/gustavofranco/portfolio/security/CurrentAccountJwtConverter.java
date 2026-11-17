package dev.gustavofranco.portfolio.security;

import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

@Component
public class CurrentAccountJwtConverter implements Converter<Jwt, AbstractAuthenticationToken> {
  private final AccountDetailsService accounts;

  @Autowired
  public CurrentAccountJwtConverter(AccountDetailsService accounts) {
    this.accounts = accounts;
  }

  @Override
  public AbstractAuthenticationToken convert(Jwt jwt) {
    try {
      if (jwt.getSubject() == null) throw new IllegalArgumentException("Subject obrigatorio.");
      var account = accounts.loadById(UUID.fromString(jwt.getSubject()));
      if (!account.isEnabled()) throw new UsernameNotFoundException("Conta inativa.");
      return UsernamePasswordAuthenticationToken.authenticated(
          account, null, account.getAuthorities());
    } catch (IllegalArgumentException | UsernameNotFoundException exception) {
      throw new OAuth2AuthenticationException(new OAuth2Error("invalid_token"), "Token invalido.");
    }
  }
}
