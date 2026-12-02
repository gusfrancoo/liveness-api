package dev.gustavofranco.portfolio.modules.users.entity;

import dev.gustavofranco.portfolio.common.persistence.AuditedEntity;
import dev.gustavofranco.portfolio.modules.accesscontrol.entity.Role;
import jakarta.persistence.*;
import java.util.HashSet;
import java.util.Set;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "users")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class User extends AuditedEntity {
  @Column(nullable = false, length = 150)
  private String name;

  @Column(nullable = false, unique = true, length = 254)
  private String email;

  @Column(nullable = false, length = 255)
  private String passwordHash;

  @Column(nullable = false)
  private boolean active = true;

  @Column(nullable = false)
  private boolean faceCollected;

  @ManyToMany(fetch = FetchType.LAZY)
  @JoinTable(
      name = "user_roles",
      joinColumns = @JoinColumn(name = "user_id"),
      inverseJoinColumns = @JoinColumn(name = "role_id"))
  private Set<Role> roles = new HashSet<>();

  public User(String name, String email, String passwordHash, Role role) {
    this.name = name;
    this.email = email;
    this.passwordHash = passwordHash;
    this.roles.add(role);
  }

  public void markFaceCollected() {
    faceCollected = true;
  }
}
