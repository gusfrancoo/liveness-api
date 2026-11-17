package dev.gustavofranco.portfolio.modules.accesscontrol.repository;

import dev.gustavofranco.portfolio.modules.accesscontrol.entity.Role;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface RoleRepository extends JpaRepository<Role, UUID> {
  Optional<Role> findByCode(String code);

  @Query("select r.code from User u join u.roles r where u.id = :userId")
  Set<String> findRoleCodes(UUID userId);

  @Query(
      "select distinct p.code from User u join u.roles r join r.permissions p where u.id = :userId")
  Set<String> findPermissionCodes(UUID userId);
}
