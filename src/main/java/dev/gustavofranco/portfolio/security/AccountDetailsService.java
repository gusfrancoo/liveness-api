package dev.gustavofranco.portfolio.security;

import dev.gustavofranco.portfolio.modules.accesscontrol.repository.RoleRepository;
import dev.gustavofranco.portfolio.modules.users.entity.User;
import dev.gustavofranco.portfolio.modules.users.repository.UserRepository;
import java.util.Locale;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class AccountDetailsService implements UserDetailsService {
  private final UserRepository users;
  private final RoleRepository roles;

  @Autowired
  public AccountDetailsService(UserRepository users, RoleRepository roles) {
    this.users = users;
    this.roles = roles;
  }

  @Override
  public AccountPrincipal loadUserByUsername(String email) {
    return principal(
        users
            .findByEmail(email.trim().toLowerCase(Locale.ROOT))
            .orElseThrow(() -> new UsernameNotFoundException("Credenciais invalidas.")));
  }

  public AccountPrincipal loadById(UUID id) {
    return principal(
        users.findById(id).orElseThrow(() -> new UsernameNotFoundException("Conta indisponivel.")));
  }

  private AccountPrincipal principal(User user) {
    return new AccountPrincipal(
        user.getId(),
        user.getName(),
        user.getEmail(),
        user.getPasswordHash(),
        user.isActive(),
        user.isFaceCollected(),
        roles.findRoleCodes(user.getId()),
        roles.findPermissionCodes(user.getId()));
  }
}
