package dev.gustavofranco.portfolio.modules.users.dto.response;

import java.util.Set;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class UserResponse {
  private UUID id;
  private String name;
  private String email;
  private boolean faceCollected;
  private Set<String> roles;
  private Set<String> permissions;
}
