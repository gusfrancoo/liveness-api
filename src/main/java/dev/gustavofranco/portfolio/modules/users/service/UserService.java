package dev.gustavofranco.portfolio.modules.users.service;

import dev.gustavofranco.portfolio.modules.users.dto.response.UserResponse;
import dev.gustavofranco.portfolio.modules.users.mapper.UserMapper;
import dev.gustavofranco.portfolio.security.AccountPrincipal;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

@Service
public class UserService {
  private final UserMapper mapper;

  @Autowired
  public UserService(UserMapper mapper) {
    this.mapper = mapper;
  }

  @PreAuthorize("hasAuthority('account:read')")
  public UserResponse me(AccountPrincipal account) {
    return mapper.toResponse(account);
  }
}
