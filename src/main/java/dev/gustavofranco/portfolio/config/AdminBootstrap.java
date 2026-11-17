package dev.gustavofranco.portfolio.config;

import dev.gustavofranco.portfolio.modules.accesscontrol.repository.RoleRepository;
import dev.gustavofranco.portfolio.modules.users.entity.User;
import dev.gustavofranco.portfolio.modules.users.repository.UserRepository;
import jakarta.validation.Validator;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@EnableConfigurationProperties(BootstrapProperties.class)
@ConditionalOnProperty(name = "app.bootstrap.enabled", havingValue = "true")
public class AdminBootstrap implements ApplicationRunner {
  private final BootstrapProperties properties;
  private final UserRepository users;
  private final RoleRepository roles;
  private final PasswordEncoder encoder;
  private final Validator validator;

  @Autowired
  public AdminBootstrap(
      BootstrapProperties properties,
      UserRepository users,
      RoleRepository roles,
      PasswordEncoder encoder,
      Validator validator) {
    this.properties = properties;
    this.users = users;
    this.roles = roles;
    this.encoder = encoder;
    this.validator = validator;
  }

  @Override
  @Transactional
  public void run(ApplicationArguments args) {
    var input = new BootstrapInput(properties.name(), properties.email(), properties.password());
    if (!validator.validate(input).isEmpty()
        || input.password().getBytes(StandardCharsets.UTF_8).length > 72) {
      throw new IllegalStateException(
          "Bootstrap exige nome, email valido e senha de 12 a 72 bytes.");
    }
    String email = input.email().trim().toLowerCase(Locale.ROOT);
    var existing = users.findByEmail(email);
    if (existing.isPresent()) {
      if (!existing.get().isActive()
          || !roles.findRoleCodes(existing.get().getId()).contains("ADMIN")) {
        throw new IllegalStateException(
            "Bootstrap conflita com uma conta existente; nenhuma permissao foi alterada.");
      }
      return;
    }
    var role =
        roles
            .findByCode("ADMIN")
            .orElseThrow(() -> new IllegalStateException("Migration ADMIN ausente."));
    users.save(new User(input.name(), email, encoder.encode(input.password()), role));
  }

  private record BootstrapInput(
      @NotBlank @Size(max = 150) String name,
      @NotBlank @Email @Size(max = 254) String email,
      @NotBlank @Size(min = 12, max = 72) String password) {}
}
