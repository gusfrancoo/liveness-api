package dev.gustavofranco.portfolio.modules.faces.mapper;

import dev.gustavofranco.portfolio.modules.faces.dto.response.FaceOperationResponse;
import dev.gustavofranco.portfolio.modules.faces.entity.FaceProcessingOperation;
import dev.gustavofranco.portfolio.modules.faces.repository.FaceOperationView;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface FaceMapper {
  @Mapping(target = "operationId", source = "id")
  FaceOperationResponse toResponse(FaceProcessingOperation operation);

  @Mapping(target = "operationId", source = "id")
  FaceOperationResponse toResponse(FaceOperationView operation);
}
