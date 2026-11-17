package dev.gustavofranco.portfolio.modules.accesscontrol.entity;

import dev.gustavofranco.portfolio.common.persistence.AuditedEntity;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "permissions")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Permission extends AuditedEntity {
  @Column(nullable = false, unique = true, length = 120)
  private String code;

  @Column(nullable = false, length = 150)
  private String name;

  @Column(columnDefinition = "text")
  private String description;
}
