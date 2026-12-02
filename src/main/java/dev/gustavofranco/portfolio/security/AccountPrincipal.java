package dev.gustavofranco.portfolio.security;

import java.util.Collection;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import lombok.Getter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

@Getter
public final class AccountPrincipal implements UserDetails {
  private final UUID id;
  private final String name;
  private final String email;
  private final transient String password;
  private final boolean enabled;
  private final boolean faceCollected;
  private final Set<String> roles;
  private final Set<String> permissions;

  public AccountPrincipal(
      UUID id,
      String name,
      String email,
      String password,
      boolean enabled,
      boolean faceCollected,
      Set<String> roles,
      Set<String> permissions) {
    this.id = id;
    this.name = name;
    this.email = email;
    this.password = password;
    this.enabled = enabled;
    this.faceCollected = faceCollected;
    this.roles = Set.copyOf(roles);
    this.permissions = Set.copyOf(permissions);
  }

  @Override
  public String getUsername() {
    return email;
  }

  @Override
  public Collection<? extends GrantedAuthority> getAuthorities() {
    Set<String> codes = new TreeSet<>(permissions);
    roles.forEach(role -> codes.add("ROLE_" + role));
    return codes.stream().map(SimpleGrantedAuthority::new).toList();
  }
}
