package dev.gustavofranco.portfolio;

import static org.assertj.core.api.Assertions.*;

import dev.gustavofranco.portfolio.modules.faces.client.FaceProcessingClient;
import dev.gustavofranco.portfolio.modules.faces.config.FaceServiceProperties;
import dev.gustavofranco.portfolio.modules.faces.exception.FaceEnrollmentException;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

class FaceProcessingClientTests {
  @Test
  void unavailablePythonProducesServiceUnavailableWithoutLeakingConnectionDetails()
      throws Exception {
    int unusedPort;
    try (var socket = new ServerSocket(0)) {
      unusedPort = socket.getLocalPort();
    }
    var properties =
        new FaceServiceProperties(
            URI.create("http://127.0.0.1:" + unusedPort),
            "portfolio",
            Duration.ofSeconds(1),
            Duration.ofSeconds(1),
            20);
    var factory =
        new JdkClientHttpRequestFactory(
            HttpClient.newBuilder().connectTimeout(properties.connectTimeout()).build());
    factory.setReadTimeout(properties.readTimeout());
    var rest =
        RestClient.builder()
            .baseUrl(properties.baseUrl().toString())
            .requestFactory(factory)
            .build();
    var client = new FaceProcessingClient(rest, properties);
    assertThatThrownBy(() -> client.send(new byte[] {1}, MediaType.IMAGE_JPEG, "user", "Name"))
        .isInstanceOfSatisfying(
            FaceEnrollmentException.class,
            error -> {
              assertThat(error.getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
              assertThat(error.getCode()).isEqualTo("FACE_SERVICE_UNAVAILABLE");
              assertThat(error.getMessage())
                  .doesNotContain("127.0.0.1", String.valueOf(unusedPort));
            });
  }
}
