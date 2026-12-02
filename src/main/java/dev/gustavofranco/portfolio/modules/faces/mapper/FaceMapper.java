package dev.gustavofranco.portfolio.modules.faces.mapper;

import dev.gustavofranco.portfolio.modules.faces.client.response.PythonFaceResponse;
import dev.gustavofranco.portfolio.modules.faces.dto.response.FaceEnrollmentResponse;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface FaceMapper {
  @Mapping(target = "identifier", source = "result.identifier")
  FaceEnrollmentResponse toResponse(PythonFaceResponse response);
}
