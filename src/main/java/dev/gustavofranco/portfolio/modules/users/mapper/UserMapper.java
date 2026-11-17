package dev.gustavofranco.portfolio.modules.users.mapper;

import dev.gustavofranco.portfolio.modules.users.dto.response.UserResponse;
import dev.gustavofranco.portfolio.security.AccountPrincipal;
import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface UserMapper {
  UserResponse toResponse(AccountPrincipal principal);
}
