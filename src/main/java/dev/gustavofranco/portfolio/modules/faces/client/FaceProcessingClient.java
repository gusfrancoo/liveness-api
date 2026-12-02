package dev.gustavofranco.portfolio.modules.faces.client;

import dev.gustavofranco.portfolio.modules.faces.client.response.PythonFaceResponse;
import dev.gustavofranco.portfolio.modules.faces.config.FaceServiceProperties;
import dev.gustavofranco.portfolio.modules.faces.exception.FaceEnrollmentException;
import java.net.SocketTimeoutException;
import java.net.http.HttpTimeoutException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

@Component
public class FaceProcessingClient {

  private final RestClient client;
  private final FaceServiceProperties properties;

  @Autowired
  public FaceProcessingClient(
      @Qualifier("faceRestClient") RestClient client, FaceServiceProperties properties) {
    this.client = client;
    this.properties = properties;
  }

  public PythonFaceResponse send(byte[] photo, MediaType contentType, String userId, String name) {
    var parts = createMultipart(photo, contentType, userId, name);

    try {
      var response = sendSaveRequest(parts);
      validateResponse(response);

      return response;
    } catch (RestClientResponseException ex) {
      throw httpFailure(ex);
    } catch (ResourceAccessException ex) {
      throw connectionFailure(ex);
    } catch (RestClientException ex) {
      throw invalidResponse();
    }
  }

  private MultiValueMap<String, Object> createMultipart(
      byte[] photo, MediaType contentType, String userId, String name) {

    var parts = new LinkedMultiValueMap<String, Object>();

    parts.add("selfie", createPhotoPart(photo, contentType));
    parts.add("id_enterprise", properties.enterpriseId());
    parts.add("external_user_id", userId);
    parts.add("name", name);

    return parts;
  }

  private HttpEntity<ByteArrayResource> createPhotoPart(byte[] photo, MediaType contentType) {
    var resource =
        new ByteArrayResource(photo) {
          @Override
          public String getFilename() {
            return MediaType.IMAGE_PNG.equals(contentType) ? "selfie.png" : "selfie.jpg";
          }
        };

    var headers = new HttpHeaders();
    headers.setContentType(contentType);

    return new HttpEntity<>(resource, headers);
  }

  private PythonFaceResponse sendSaveRequest(MultiValueMap<String, Object> parts) {
    return client
        .post()
        .uri("/api/save")
        .contentType(MediaType.MULTIPART_FORM_DATA)
        .body(parts)
        .retrieve()
        .body(PythonFaceResponse.class);
  }

  private void validateResponse(PythonFaceResponse response) {
    if (response == null
        || !"success".equals(response.status())
        || response.result() == null
        || response.result().identifier() == null
        || response.result().identifier().isBlank()) {
      throw invalidResponse();
    }
  }

  private FaceEnrollmentException httpFailure(RestClientResponseException ex) {
    int status = ex.getStatusCode().value();

    if (status == 400 || status == 422) {
      return new FaceEnrollmentException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "FACE_REJECTED",
          "Nao foi possivel cadastrar a face. Envie outra foto com o rosto visivel.");
    }

    return invalidResponse();
  }

  private FaceEnrollmentException connectionFailure(ResourceAccessException ex) {
    for (Throwable cause = ex; cause != null; cause = cause.getCause()) {
      if (cause instanceof HttpTimeoutException || cause instanceof SocketTimeoutException) {
        return new FaceEnrollmentException(
            HttpStatus.GATEWAY_TIMEOUT,
            "FACE_SERVICE_TIMEOUT",
            "O servico facial excedeu o tempo de resposta.");
      }
    }

    return new FaceEnrollmentException(
        HttpStatus.SERVICE_UNAVAILABLE,
        "FACE_SERVICE_UNAVAILABLE",
        "O servico facial esta indisponivel.");
  }

  private FaceEnrollmentException invalidResponse() {
    return new FaceEnrollmentException(
        HttpStatus.BAD_GATEWAY,
        "FACE_SERVICE_ERROR",
        "O servico facial nao retornou uma resposta valida.");
  }
}
