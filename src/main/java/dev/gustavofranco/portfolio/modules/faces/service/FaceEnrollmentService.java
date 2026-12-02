package dev.gustavofranco.portfolio.modules.faces.service;

import dev.gustavofranco.portfolio.modules.faces.client.FaceProcessingClient;
import dev.gustavofranco.portfolio.modules.faces.dto.response.FaceEnrollmentResponse;
import dev.gustavofranco.portfolio.modules.faces.exception.FaceEnrollmentException;
import dev.gustavofranco.portfolio.modules.faces.mapper.FaceMapper;
import dev.gustavofranco.portfolio.security.AccountPrincipal;
import java.io.IOException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
public class FaceEnrollmentService {

  private final FaceProcessingClient client;
  private final FaceMapper mapper;

  @Autowired
  public FaceEnrollmentService(FaceProcessingClient client, FaceMapper mapper) {
    this.client = client;
    this.mapper = mapper;
  }

  @PreAuthorize("hasAuthority('faces:register')")
  public FaceEnrollmentResponse save(AccountPrincipal account, MultipartFile selfie) {
    MediaType contentType = validatePhoto(selfie);
    byte[] photo = readPhoto(selfie);
    String userId = account.getId().toString();

    var response = client.send(photo, contentType, userId, account.getName());

    return mapper.toResponse(response);
  }

  private MediaType validatePhoto(MultipartFile selfie) {
    if (selfie.isEmpty()) {
      throw new FaceEnrollmentException(
          HttpStatus.BAD_REQUEST, "INVALID_FACE_PHOTO", "Envie uma foto nao vazia.");
    }

    if (selfie.getSize() > 5 * 1024 * 1024) {
      throw new FaceEnrollmentException(
          HttpStatus.PAYLOAD_TOO_LARGE, "UPLOAD_TOO_LARGE", "A foto deve ter no maximo 5 MB.");
    }

    String type = selfie.getContentType();
    if (!MediaType.IMAGE_JPEG_VALUE.equals(type) && !MediaType.IMAGE_PNG_VALUE.equals(type)) {
      throw new FaceEnrollmentException(
          HttpStatus.UNSUPPORTED_MEDIA_TYPE,
          "UNSUPPORTED_IMAGE_TYPE",
          "Envie uma foto JPEG ou PNG.");
    }

    return MediaType.parseMediaType(type);
  }

  private byte[] readPhoto(MultipartFile selfie) {
    try {
      return selfie.getBytes();
    } catch (IOException ex) {
      throw new FaceEnrollmentException(
          HttpStatus.BAD_REQUEST, "INVALID_FACE_PHOTO", "Nao foi possivel ler a foto enviada.");
    }
  }
}
