package dev.gustavofranco.portfolio;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.sun.net.httpserver.HttpServer;
import dev.gustavofranco.portfolio.config.AdminBootstrap;
import dev.gustavofranco.portfolio.config.BootstrapProperties;
import dev.gustavofranco.portfolio.modules.accesscontrol.repository.RoleRepository;
import dev.gustavofranco.portfolio.modules.faces.service.FaceOperationService;
import dev.gustavofranco.portfolio.modules.faces.service.FaceProcessingWorker;
import dev.gustavofranco.portfolio.modules.users.repository.UserRepository;
import jakarta.validation.Validator;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.KeyPairGenerator;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

@Import(TestcontainersConfiguration.class)
@SpringBootTest(
    properties = {
      "app.bootstrap.enabled=true",
      "app.bootstrap.name=Test Admin",
      "app.bootstrap.email=admin@example.test",
      "app.bootstrap.password=test-password-12345",
      "app.faces.worker-initial-delay=1h",
      "app.faces.pending-limit=2"
    })
@AutoConfigureMockMvc
class PortfolioApiApplicationTests {
  private static final String ROLE_ID = "10000000-0000-0000-0000-000000000001";
  private static final String PERMISSION_ID = "20000000-0000-0000-0000-000000000001";
  private static final String FACE_PERMISSION_ID = "20000000-0000-0000-0000-000000000002";
  private static final String FACE_PATH = "/api/v1/users/me/face";
  private static final byte[] PHOTO =
      Base64.getDecoder()
          .decode(
              "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+aWQAAAABJRU5ErkJggg==");
  private static HttpServer python;
  private static ExecutorService pythonExecutor;
  private static final AtomicInteger pythonCalls = new AtomicInteger();
  private static volatile String pythonRequest;
  private static volatile String pythonContentType;
  private static volatile int pythonStatus = 200;
  private static volatile String pythonResponse;
  private static volatile long pythonDelay;
  private static volatile CountDownLatch pythonEntered = new CountDownLatch(0);
  private static volatile CountDownLatch pythonRelease = new CountDownLatch(0);
  @Autowired MockMvc mvc;
  @Autowired JdbcTemplate jdbc;
  @Autowired ObjectMapper mapper;
  @Autowired AdminBootstrap bootstrap;
  @Autowired UserRepository users;
  @Autowired RoleRepository roles;
  @Autowired PasswordEncoder passwords;
  @Autowired Validator validator;
  @Autowired JwtEncoder encoder;
  @Autowired FaceProcessingWorker worker;
  @Autowired FaceOperationService operations;

  @DynamicPropertySource
  static void keys(DynamicPropertyRegistry properties) throws Exception {
    python = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    pythonExecutor = Executors.newVirtualThreadPerTaskExecutor();
    python.setExecutor(pythonExecutor);
    python.createContext(
        "/api/save",
        exchange -> {
          pythonCalls.incrementAndGet();
          pythonRequest =
              new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.ISO_8859_1);
          pythonContentType = exchange.getRequestHeaders().getFirst("Content-Type");
          int status = pythonStatus;
          byte[] body = pythonResponse.getBytes(StandardCharsets.UTF_8);
          try {
            pythonEntered.countDown();
            pythonRelease.await(5, TimeUnit.SECONDS);
            Thread.sleep(pythonDelay);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, body.length);
            exchange.getResponseBody().write(body);
          } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
          } finally {
            exchange.close();
          }
        });
    python.start();
    properties.add("app.faces.base-url", () -> "http://127.0.0.1:" + python.getAddress().getPort());
    properties.add("app.faces.enterprise-id", () -> "portfolio-test");
    properties.add("app.faces.read-timeout", () -> "2s");
    var generator = KeyPairGenerator.getInstance("RSA");
    generator.initialize(2048);
    var pair = generator.generateKeyPair();
    var directory = Files.createTempDirectory("portfolio-jwt-test-");
    var privateKey = directory.resolve("private.pem");
    var publicKey = directory.resolve("public.pem");
    Files.writeString(privateKey, pem("PRIVATE KEY", pair.getPrivate().getEncoded()));
    Files.writeString(publicKey, pem("PUBLIC KEY", pair.getPublic().getEncoded()));
    privateKey.toFile().deleteOnExit();
    publicKey.toFile().deleteOnExit();
    directory.toFile().deleteOnExit();
    properties.add("app.jwt.private-key", () -> privateKey.toUri().toString());
    properties.add("app.jwt.public-key", () -> publicKey.toUri().toString());
  }

  @AfterAll
  static void stopPythonStub() {
    if (python != null) python.stop(0);
    if (pythonExecutor != null) pythonExecutor.shutdownNow();
  }

  private static String pem(String type, byte[] bytes) {
    return "-----BEGIN "
        + type
        + "-----\n"
        + Base64.getMimeEncoder(64, new byte[] {10}).encodeToString(bytes)
        + "\n-----END "
        + type
        + "-----\n";
  }

  @BeforeEach
  void resetAccounts() {
    pythonCalls.set(0);
    pythonRequest = null;
    pythonContentType = null;
    pythonStatus = 200;
    pythonResponse = "{\"status\":\"success\",\"result\":{\"identifier\":\"face-reference-123\"}}";
    pythonDelay = 0;
    pythonEntered = new CountDownLatch(0);
    pythonRelease = new CountDownLatch(0);
    jdbc.update("delete from face_processing_operations");
    jdbc.update("delete from user_roles");
    jdbc.update("delete from users");
    jdbc.update("delete from role_permissions");
    jdbc.update("delete from roles where code <> 'ADMIN'");
    jdbc.update("delete from permissions where code not in ('account:read', 'faces:register')");
    jdbc.update(
        "insert into role_permissions(role_id, permission_id) values (?::uuid, ?::uuid)",
        ROLE_ID,
        PERMISSION_ID);
    bootstrap.run(new DefaultApplicationArguments());
  }

  private void grantFaceEnrollment() {
    jdbc.update(
        "insert into role_permissions(role_id, permission_id) values (?::uuid, ?::uuid)",
        ROLE_ID,
        FACE_PERMISSION_ID);
  }

  private MockMultipartFile photo() {
    return new MockMultipartFile("selfie", "original.png", "image/png", PHOTO);
  }

  @Test
  void faceEnrollmentForwardsPhotoAndAuthenticatedIdentityToPython() throws Exception {
    grantFaceEnrollment();
    String token = login();
    String userId = users.findByEmail("admin@example.test").orElseThrow().getId().toString();
    String accepted =
        mvc.perform(
                multipart(FACE_PATH)
                    .file(photo())
                    .param("external_user_id", "forged-user")
                    .param("name", "forged-name")
                    .param("id_enterprise", "forged-enterprise")
                    .param("faceCollected", "true")
                    .header("Authorization", "Bearer " + token)
                    .header("Origin", "http://localhost:3000"))
            .andExpect(status().isAccepted())
            .andExpect(header().string("Retry-After", "5"))
            .andExpect(jsonPath("$.status").value("PENDING"))
            .andExpect(jsonPath("$.operationId").isNotEmpty())
            .andExpect(jsonPath("$.passwordHash").doesNotExist())
            .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:3000"))
            .andReturn()
            .getResponse()
            .getContentAsString();
    String operationId = mapper.readTree(accepted).get("operationId").asString();
    assertThat(pythonCalls.get()).isZero();
    mvc.perform(get("/api/v1/users/me").header("Authorization", "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.faceCollected").value(false));
    worker.processNext();
    mvc.perform(get("/api/v1/users/me").header("Authorization", "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.faceCollected").value(true));
    mvc.perform(
            get(FACE_PATH + "/operations/" + operationId)
                .header("Authorization", "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("COMPLETED"))
        .andExpect(jsonPath("$.identifier").value("face-reference-123"))
        .andExpect(jsonPath("$.photo").doesNotExist());
    assertThat(
            jdbc.queryForObject(
                "select photo is null from face_processing_operations where id = ?::uuid",
                Boolean.class,
                operationId))
        .isTrue();
    assertThat(pythonCalls.get()).isEqualTo(1);
    assertThat(pythonContentType).startsWith("multipart/form-data;boundary=");
    assertThat(pythonRequest)
        .contains(
            "name=\"selfie\"",
            "filename=\"selfie.png\"",
            "Content-Type: image/png",
            new String(PHOTO, StandardCharsets.ISO_8859_1))
        .doesNotContain("forged-user", "forged-name", "forged-enterprise", "test-password-12345");
    assertPythonPart("external_user_id", userId);
    assertPythonPart("name", "Test Admin");
    assertPythonPart("id_enterprise", "portfolio-test");
  }

  private void assertPythonPart(String name, String expected) {
    int part = pythonRequest.indexOf("name=\"" + name + "\"");
    assertThat(part).isGreaterThanOrEqualTo(0);
    int start = pythonRequest.indexOf("\r\n\r\n", part) + 4;
    int end = pythonRequest.indexOf("\r\n--", start);
    assertThat(pythonRequest.substring(start, end)).isEqualTo(expected);
  }

  @Test
  void faceEnrollmentRequiresTokenAndCurrentPermissionEvenForAdmin() throws Exception {
    mvc.perform(multipart(FACE_PATH).file(photo())).andExpect(status().isUnauthorized());
    String token = login();
    mvc.perform(multipart(FACE_PATH).file(photo()).header("Authorization", "Bearer " + token))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    grantFaceEnrollment();
    mvc.perform(multipart(FACE_PATH).file(photo()).header("Authorization", "Bearer " + token))
        .andExpect(status().isAccepted());
    jdbc.update("delete from role_permissions where permission_id = ?::uuid", FACE_PERMISSION_ID);
    mvc.perform(multipart(FACE_PATH).file(photo()).header("Authorization", "Bearer " + token))
        .andExpect(status().isForbidden());
    mvc.perform(get(FACE_PATH + "/operations/latest").header("Authorization", "Bearer " + token))
        .andExpect(status().isForbidden());
    worker.processNext();
    assertThat(pythonCalls.get()).isZero();
    assertThat(
            jdbc.queryForObject("select error_code from face_processing_operations", String.class))
        .isEqualTo("FACE_PERMISSION_REVOKED");
  }

  @Test
  void faceEnrollmentRejectsMissingEmptyUnsupportedAndOversizedPhotosBeforeCallingPython()
      throws Exception {
    grantFaceEnrollment();
    String bearer = "Bearer " + login();
    mvc.perform(multipart(FACE_PATH).header("Authorization", bearer))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    mvc.perform(
            multipart(FACE_PATH)
                .file(new MockMultipartFile("selfie", "photo.png", "image/png", new byte[0]))
                .header("Authorization", bearer))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("INVALID_FACE_PHOTO"));
    mvc.perform(
            multipart(FACE_PATH)
                .file(new MockMultipartFile("selfie", "photo.gif", "image/gif", PHOTO))
                .header("Authorization", bearer))
        .andExpect(status().isUnsupportedMediaType())
        .andExpect(jsonPath("$.code").value("UNSUPPORTED_IMAGE_TYPE"));
    mvc.perform(
            multipart(FACE_PATH)
                .file(
                    new MockMultipartFile(
                        "selfie", "photo.png", "image/png", new byte[5 * 1024 * 1024 + 1]))
                .header("Authorization", bearer))
        .andExpect(status().isPayloadTooLarge())
        .andExpect(jsonPath("$.code").value("UPLOAD_TOO_LARGE"));
    mvc.perform(
            post(FACE_PATH)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}")
                .header("Authorization", bearer))
        .andExpect(status().isUnsupportedMediaType())
        .andExpect(jsonPath("$.code").value("UNSUPPORTED_MEDIA_TYPE"));
    assertThat(pythonCalls.get()).isZero();
  }

  @Test
  void faceEnrollmentTranslatesPythonFailuresWithoutExposingInternalDetails() throws Exception {
    grantFaceEnrollment();
    String bearer = "Bearer " + login();
    for (int upstreamStatus : List.of(400, 422, 401, 500)) {
      jdbc.update("delete from face_processing_operations");
      pythonStatus = upstreamStatus;
      pythonResponse = "{\"detail\":\"private-python-path-and-password\"}";
      submitOperation(bearer);
      worker.processNext();
      mvc.perform(get(FACE_PATH + "/operations/latest").header("Authorization", bearer))
          .andExpect(status().isOk())
          .andExpect(
              jsonPath("$.status")
                  .value(upstreamStatus == 400 || upstreamStatus == 422 ? "FAILED" : "UNKNOWN"))
          .andExpect(
              jsonPath("$.errorCode")
                  .value(
                      upstreamStatus == 400 || upstreamStatus == 422
                          ? "FACE_REJECTED"
                          : "FACE_SERVICE_ERROR"))
          .andExpect(header().exists("X-Request-Id"))
          .andExpect(
              content()
                  .string(
                      org.hamcrest.Matchers.not(
                          org.hamcrest.Matchers.containsString("private-python"))));
    }
    pythonStatus = 200;
    for (String response :
        List.of("{", "{}", "{\"status\":\"success\",\"result\":{\"identifier\":\"\"}}")) {
      jdbc.update("delete from face_processing_operations");
      pythonResponse = response;
      submitOperation(bearer);
      worker.processNext();
      mvc.perform(get(FACE_PATH + "/operations/latest").header("Authorization", bearer))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.status").value("UNKNOWN"))
          .andExpect(jsonPath("$.errorCode").value("FACE_SERVICE_ERROR"));
    }
    assertThat(pythonCalls.get()).isEqualTo(7);
    mvc.perform(get("/api/v1/users/me").header("Authorization", bearer))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.faceCollected").value(false));
  }

  @Test
  void faceEnrollmentTimesOutWithoutRetryingTheSave() throws Exception {
    grantFaceEnrollment();
    pythonDelay = 3000;
    String bearer = "Bearer " + login();
    String id = submitOperation(bearer);
    worker.processNext();
    mvc.perform(get(FACE_PATH + "/operations/" + id).header("Authorization", bearer))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("UNKNOWN"))
        .andExpect(jsonPath("$.errorCode").value("FACE_SERVICE_TIMEOUT"));
    mvc.perform(multipart(FACE_PATH).file(photo()).header("Authorization", bearer))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("FACE_OPERATION_ACTIVE"));
    worker.processNext();
    assertThat(pythonCalls.get()).isEqualTo(1);
    mvc.perform(get("/api/v1/users/me").header("Authorization", bearer))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.faceCollected").value(false));
  }

  @Test
  void failedNewCollectionDoesNotClearPreviouslyCollectedFace() throws Exception {
    grantFaceEnrollment();
    String bearer = "Bearer " + login();
    submitOperation(bearer);
    worker.processNext();
    mvc.perform(get("/api/v1/users/me").header("Authorization", bearer))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.faceCollected").value(true));

    pythonStatus = 400;
    pythonResponse = "{\"detail\":\"Nenhuma face detectada\"}";
    submitOperation(bearer);
    worker.processNext();
    mvc.perform(get(FACE_PATH + "/operations/latest").header("Authorization", bearer))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("FAILED"));
    mvc.perform(get("/api/v1/users/me").header("Authorization", bearer))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.faceCollected").value(true));
  }

  @Test
  void migrationMarksOnlyUsersWithPreviouslyCompletedOperationsAsCollected() {
    String schema = "face_flag_upgrade_test";
    var source = Objects.requireNonNull(jdbc.getDataSource());
    try {
      Flyway.configure()
          .dataSource(source)
          .schemas(schema)
          .defaultSchema(schema)
          .target("4")
          .load()
          .migrate();

      UUID collected = UUID.randomUUID();
      UUID uncertain = UUID.randomUUID();
      for (UUID userId : List.of(collected, uncertain)) {
        jdbc.update(
            "insert into face_flag_upgrade_test.users (id, name, email, password_hash, active, created_at, updated_at) values (?, 'Test', ?, 'unused', true, now(), now())",
            userId,
            userId + "@example.test");
        jdbc.update(
            "insert into face_flag_upgrade_test.face_processing_operations (id, user_id, request_key, user_name, status, content_type, identifier, created_at, updated_at) values (?, ?, ?, 'Test', ?, 'image/png', ?, now(), now())",
            UUID.randomUUID(),
            userId,
            UUID.randomUUID(),
            userId.equals(collected) ? "COMPLETED" : "UNKNOWN",
            userId.equals(collected) ? "legacy-confirmed" : null);
      }

      Flyway.configure().dataSource(source).schemas(schema).defaultSchema(schema).load().migrate();
      assertThat(
              jdbc.queryForObject(
                  "select face_collected from face_flag_upgrade_test.users where id = ?",
                  Boolean.class,
                  collected))
          .isTrue();
      assertThat(
              jdbc.queryForObject(
                  "select face_collected from face_flag_upgrade_test.users where id = ?",
                  Boolean.class,
                  uncertain))
          .isFalse();
    } finally {
      jdbc.execute("drop schema if exists face_flag_upgrade_test cascade");
    }
  }

  private String submitOperation(String bearer) throws Exception {
    String json =
        mvc.perform(multipart(FACE_PATH).file(photo()).header("Authorization", bearer))
            .andExpect(status().isAccepted())
            .andExpect(jsonPath("$.status").value("PENDING"))
            .andReturn()
            .getResponse()
            .getContentAsString();
    return mapper.readTree(json).get("operationId").asString();
  }

  private String anotherAccountToken() {
    UUID id = UUID.randomUUID();
    jdbc.update(
        "insert into users values (?, ?, ?, ?, true, now(), now())",
        id,
        "Other User",
        id + "@example.test",
        "unused-password-hash");
    jdbc.update("insert into user_roles values (?, ?::uuid)", id, ROLE_ID);
    return "Bearer "
        + signedToken(
            "portfolio-api", "portfolio-web", Instant.now().plusSeconds(300), id.toString());
  }

  @Test
  void persistedOperationCanBePolledWhilePythonIsStillProcessingWithoutDuplicateExecution()
      throws Exception {
    grantFaceEnrollment();
    String bearer = "Bearer " + login();
    String id = submitOperation(bearer);
    pythonEntered = new CountDownLatch(1);
    pythonRelease = new CountDownLatch(1);
    var running = pythonExecutor.submit(worker::processNext);
    try {
      assertThat(pythonEntered.await(3, TimeUnit.SECONDS)).isTrue();
      mvc.perform(get(FACE_PATH + "/operations/" + id).header("Authorization", bearer))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.status").value("PROCESSING"));
      worker.processNext();
      assertThat(pythonCalls.get()).isEqualTo(1);
    } finally {
      pythonRelease.countDown();
    }
    running.get(5, TimeUnit.SECONDS);
    mvc.perform(get(FACE_PATH + "/operations/latest").header("Authorization", bearer))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("COMPLETED"));
  }

  @Test
  void operationLookupIsScopedToOwnerAndRejectsMalformedIds() throws Exception {
    grantFaceEnrollment();
    String bearer = "Bearer " + login();
    String id = submitOperation(bearer);
    mvc.perform(get(FACE_PATH + "/operations/" + id)).andExpect(status().isUnauthorized());
    mvc.perform(get(FACE_PATH + "/operations/" + id).header("Authorization", anotherAccountToken()))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("FACE_OPERATION_NOT_FOUND"));
    mvc.perform(get(FACE_PATH + "/operations/not-an-id").header("Authorization", bearer))
        .andExpect(status().isBadRequest());
    mvc.perform(
            get(FACE_PATH + "/operations/latest").header("Authorization", anotherAccountToken()))
        .andExpect(status().isNotFound());
  }

  @Test
  void pendingQueueIsBoundedAndDuplicateSubmissionsAreRejected() throws Exception {
    grantFaceEnrollment();
    String bearer = "Bearer " + login();
    submitOperation(bearer);
    mvc.perform(multipart(FACE_PATH).file(photo()).header("Authorization", bearer))
        .andExpect(status().isConflict());
    submitOperation(anotherAccountToken());
    mvc.perform(multipart(FACE_PATH).file(photo()).header("Authorization", anotherAccountToken()))
        .andExpect(status().isServiceUnavailable())
        .andExpect(jsonPath("$.code").value("FACE_QUEUE_FULL"));
    assertThat(
            jdbc.queryForObject("select count(*) from face_processing_operations", Integer.class))
        .isEqualTo(2);
    assertThat(pythonCalls.get()).isZero();
  }

  @Test
  void expiredProcessingIsMarkedUnknownAndNeverReplayed() throws Exception {
    grantFaceEnrollment();
    String bearer = "Bearer " + login();
    String id = submitOperation(bearer);
    assertThat(operations.findAndStartNextPendingOperation()).isPresent();
    jdbc.update(
        "update face_processing_operations set processing_deadline = now() - interval '1 minute' where id = ?::uuid",
        id);
    worker.processNext();
    mvc.perform(get(FACE_PATH + "/operations/" + id).header("Authorization", bearer))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("UNKNOWN"))
        .andExpect(jsonPath("$.errorCode").value("PROCESSING_INTERRUPTED"));
    assertThat(
            jdbc.queryForObject(
                "select photo is null from face_processing_operations where id = ?::uuid",
                Boolean.class,
                id))
        .isTrue();
    assertThat(pythonCalls.get()).isZero();
  }

  @Test
  void repeatedSubmissionKeyReturnsSameOperationEvenAfterCompletion() throws Exception {
    grantFaceEnrollment();
    String bearer = "Bearer " + login();
    String key = UUID.randomUUID().toString();
    String first =
        mvc.perform(
                multipart(FACE_PATH)
                    .file(photo())
                    .header("Authorization", bearer)
                    .header("Idempotency-Key", key))
            .andExpect(status().isAccepted())
            .andReturn()
            .getResponse()
            .getContentAsString();
    String id = mapper.readTree(first).get("operationId").asString();
    worker.processNext();
    mvc.perform(
            multipart(FACE_PATH)
                .file(photo())
                .header("Authorization", bearer)
                .header("Idempotency-Key", key))
        .andExpect(status().isAccepted())
        .andExpect(jsonPath("$.operationId").value(id))
        .andExpect(jsonPath("$.status").value("COMPLETED"));
    worker.processNext();
    assertThat(pythonCalls.get()).isEqualTo(1);
    assertThat(
            jdbc.queryForObject("select count(*) from face_processing_operations", Integer.class))
        .isEqualTo(1);
  }

  @Test
  void concurrentSubmissionsWithSameKeyCreateOnlyOneOperation() throws Exception {
    grantFaceEnrollment();
    String bearer = "Bearer " + login();
    String key = UUID.randomUUID().toString();
    var start = new CountDownLatch(1);
    java.util.concurrent.Callable<String> submit =
        () -> {
          start.await();
          return mvc.perform(
                  multipart(FACE_PATH)
                      .file(photo())
                      .header("Authorization", bearer)
                      .header("Idempotency-Key", key))
              .andExpect(status().isAccepted())
              .andReturn()
              .getResponse()
              .getContentAsString();
        };
    var first = pythonExecutor.submit(submit);
    var second = pythonExecutor.submit(submit);
    start.countDown();
    assertThat(mapper.readTree(first.get(5, TimeUnit.SECONDS)).get("operationId").asString())
        .isEqualTo(mapper.readTree(second.get(5, TimeUnit.SECONDS)).get("operationId").asString());
    assertThat(
            jdbc.queryForObject("select count(*) from face_processing_operations", Integer.class))
        .isEqualTo(1);
  }

  private String login() throws Exception {
    String json =
        mvc.perform(
                post("/api/v1/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        "{\"email\":\"admin@example.test\",\"password\":\"test-password-12345\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.tokenType").value("Bearer"))
            .andExpect(jsonPath("$.accessToken").isNotEmpty())
            .andExpect(jsonPath("$.expiresIn").value(7200))
            .andExpect(
                header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")))
            .andReturn()
            .getResponse()
            .getContentAsString();
    return mapper.readTree(json).get("accessToken").asString();
  }

  private void me(String token, int status) throws Exception {
    mvc.perform(get("/api/v1/users/me").header("Authorization", "Bearer " + token))
        .andExpect(status().is(status));
  }

  private String signedToken(String issuer, String audience, Instant expiration, String subject) {
    var claims =
        JwtClaimsSet.builder()
            .issuer(issuer)
            .audience(List.of(audience))
            .subject(subject)
            .issuedAt(Instant.now().minusSeconds(600))
            .expiresAt(expiration)
            .build();
    return encoder
        .encode(JwtEncoderParameters.from(JwsHeader.with(SignatureAlgorithm.RS256).build(), claims))
        .getTokenValue();
  }

  @Test
  void loginAndProfileUseRealJwtAndExposeOnlyPublicFields() throws Exception {
    String token = login();
    mvc.perform(get("/api/v1/users/me").header("Authorization", "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(
            jsonPath("$.id")
                .value(users.findByEmail("admin@example.test").orElseThrow().getId().toString()))
        .andExpect(jsonPath("$.name").value("Test Admin"))
        .andExpect(jsonPath("$.faceCollected").value(false))
        .andExpect(jsonPath("$.email").value("admin@example.test"))
        .andExpect(jsonPath("$.roles[0]").value("ADMIN"))
        .andExpect(jsonPath("$.permissions[0]").value("account:read"))
        .andExpect(jsonPath("$.password").doesNotExist())
        .andExpect(jsonPath("$.passwordHash").doesNotExist());
    assertThat(users.findByEmail("admin@example.test").orElseThrow().getPasswordHash())
        .startsWith("$2");
  }

  @Test
  void badCredentialsAreGeneric() throws Exception {
    for (String email : List.of("admin@example.test", "unknown@example.test")) {
      mvc.perform(
              post("/api/v1/auth/login")
                  .contentType(MediaType.APPLICATION_JSON)
                  .content(
                      mapper.writeValueAsString(
                          Map.of("email", email, "password", "wrong-password"))))
          .andExpect(status().isUnauthorized())
          .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
          .andExpect(jsonPath("$.message").value("Credenciais invalidas."));
    }
    mvc.perform(
            post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    mapper.writeValueAsString(
                        Map.of("email", "admin@example.test", "password", "é".repeat(50)))))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
  }

  @Test
  void validationAndMalformedJsonUseErrorWrapper() throws Exception {
    mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content("{}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
        .andExpect(jsonPath("$.errors").isNotEmpty())
        .andExpect(jsonPath("$.traceId").isNotEmpty())
        .andExpect(header().exists("X-Request-Id"));
    mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content("{"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
  }

  @Test
  void missingOrInvalidTokenReturns401() throws Exception {
    mvc.perform(get("/api/v1/users/me"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
        .andExpect(jsonPath("$.traceId").isNotEmpty());
    me("not-a-jwt", 401);
  }

  @Test
  void jwtValidationRejectsExpiredWrongIssuerAudienceSubjectAndSignature() throws Exception {
    String subject = users.findByEmail("admin@example.test").orElseThrow().getId().toString();
    me(
        signedToken("portfolio-api", "portfolio-web", Instant.now().minusSeconds(120), subject),
        401);
    me(signedToken("wrong-issuer", "portfolio-web", Instant.now().plusSeconds(300), subject), 401);
    me(
        signedToken("portfolio-api", "wrong-audience", Instant.now().plusSeconds(300), subject),
        401);
    me(
        signedToken("portfolio-api", "portfolio-web", Instant.now().plusSeconds(300), "not-a-uuid"),
        401);
    me(
        signedToken(
            "portfolio-api",
            "portfolio-web",
            Instant.now().plusSeconds(300),
            UUID.randomUUID().toString()),
        401);
    for (String missing : List.of("aud", "sub", "exp")) {
      var builder = JwtClaimsSet.builder().issuer("portfolio-api").issuedAt(Instant.now());
      if (!missing.equals("aud")) builder.audience(List.of("portfolio-web"));
      if (!missing.equals("sub")) builder.subject(subject);
      if (!missing.equals("exp")) builder.expiresAt(Instant.now().plusSeconds(300));
      me(
          encoder
              .encode(
                  JwtEncoderParameters.from(
                      JwsHeader.with(SignatureAlgorithm.RS256).build(), builder.build()))
              .getTokenValue(),
          401);
    }
    String token = login();
    String[] parts = token.split("\\.");
    byte[] signature = Base64.getUrlDecoder().decode(parts[2]);
    signature[0] ^= 1;
    me(
        parts[0]
            + "."
            + parts[1]
            + "."
            + Base64.getUrlEncoder().withoutPadding().encodeToString(signature),
        401);
  }

  @Test
  void adminHasNoPermissionBypassAndChangesApplyWithSameToken() throws Exception {
    String token = login();
    jdbc.update("delete from role_permissions");
    mvc.perform(get("/api/v1/users/me").header("Authorization", "Bearer " + token))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    jdbc.update(
        "insert into role_permissions(role_id, permission_id) values (?::uuid, ?::uuid)",
        ROLE_ID,
        PERMISSION_ID);
    me(token, 200);
  }

  @Test
  void removingRoleOrDeactivatingAccountAffectsExistingToken() throws Exception {
    String token = login();
    jdbc.update("delete from user_roles");
    me(token, 403);
    jdbc.update("update users set active = false");
    me(token, 401);
  }

  @Test
  void authoritiesAreUnionOfAssignedProfilesWithoutDuplicates() throws Exception {
    UUID secondRole = UUID.randomUUID();
    UUID extraPermission = UUID.randomUUID();
    jdbc.update(
        "insert into roles values (?, 'REVIEWER', 'Reviewer', null, now(), now())", secondRole);
    jdbc.update(
        "insert into permissions values (?, 'users:read', 'Read users', null, now(), now())",
        extraPermission);
    jdbc.update("insert into role_permissions values (?, ?)", secondRole, extraPermission);
    jdbc.update("insert into role_permissions values (?, ?::uuid)", secondRole, PERMISSION_ID);
    UUID userId = users.findByEmail("admin@example.test").orElseThrow().getId();
    jdbc.update("insert into user_roles values (?, ?)", userId, secondRole);
    mvc.perform(get("/api/v1/users/me").header("Authorization", "Bearer " + login()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.roles.length()").value(2))
        .andExpect(jsonPath("$.permissions.length()").value(2));
  }

  @Test
  void bootstrapIsIdempotentAndDoesNotResetPasswordOrPromoteAccounts() {
    var existing = users.findByEmail("admin@example.test").orElseThrow();
    String hash = existing.getPasswordHash();
    bootstrap.run(new DefaultApplicationArguments());
    assertThat(users.count()).isEqualTo(1);
    assertThat(users.findById(existing.getId()).orElseThrow().getPasswordHash()).isEqualTo(hash);
    jdbc.update("delete from user_roles");
    assertThatThrownBy(() -> bootstrap.run(new DefaultApplicationArguments()))
        .isInstanceOf(IllegalStateException.class);
    assertThat(jdbc.queryForObject("select count(*) from user_roles", Long.class)).isZero();
  }

  @Test
  void bootstrapRejectsInvalidCredentials() {
    var invalid =
        new AdminBootstrap(
            new BootstrapProperties(true, "Admin", "invalid", "short"),
            users,
            roles,
            passwords,
            validator);
    assertThatThrownBy(() -> invalid.run(new DefaultApplicationArguments()))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  void databaseEnforcesUniqueNormalizedEmailAndReferentialIntegrity() {
    var existing = users.findByEmail("admin@example.test").orElseThrow();
    assertThatThrownBy(() ->
            jdbc.update(
                "insert into users values (?, 'Test', 'admin@example.test', 'hash', true, now(), now())",
                UUID.randomUUID()))
        .isInstanceOf(DataIntegrityViolationException.class);
    assertThatThrownBy(() ->
            jdbc.update(
                "insert into users values (?, 'Test', 'UPPER@example.test', 'hash', true, now(), now())",
                UUID.randomUUID()))
        .isInstanceOf(DataIntegrityViolationException.class);
    assertThatThrownBy(() ->
            jdbc.update("insert into user_roles values (?, ?::uuid)", existing.getId(), ROLE_ID))
        .isInstanceOf(DataIntegrityViolationException.class);
    assertThatThrownBy(() ->
            jdbc.update("insert into user_roles values (?, ?::uuid)", UUID.randomUUID(), ROLE_ID))
        .isInstanceOf(DataIntegrityViolationException.class);
    assertThatThrownBy(() -> jdbc.update("delete from roles where code = 'ADMIN'"))
        .isInstanceOf(DataIntegrityViolationException.class);
    assertThatThrownBy(() ->
            jdbc.update(
                "insert into permissions values (?, 'account:read', 'Duplicate', null, now(), now())",
                UUID.randomUUID()))
        .isInstanceOf(DataIntegrityViolationException.class);
    assertThatThrownBy(() ->
            jdbc.update(
                "insert into roles values (?, 'ADMIN', 'Duplicate', null, now(), now())",
                UUID.randomUUID()))
        .isInstanceOf(DataIntegrityViolationException.class);
    assertThatThrownBy(() ->
            jdbc.update(
                "insert into role_permissions values (?::uuid, ?::uuid)", ROLE_ID, PERMISSION_ID))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void corsAllowsConfiguredOriginAndRejectsOthers() throws Exception {
    mvc.perform(
            options("/api/v1/users/me")
                .header("Origin", "http://localhost:3000")
                .header("Access-Control-Request-Method", "GET")
                .header("Access-Control-Request-Headers", "Authorization"))
        .andExpect(status().isOk())
        .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:3000"));
    mvc.perform(
            options("/api/v1/users/me")
                .header("Origin", "https://untrusted.example")
                .header("Access-Control-Request-Method", "GET"))
        .andExpect(status().isForbidden());
  }

  @Test
  void browserCanLoginAndReadProfileWithBearerWithoutCookies() throws Exception {
    String origin = "http://localhost:3000";

    mvc.perform(
            options("/api/v1/auth/login")
                .header("Origin", origin)
                .header("Access-Control-Request-Method", "POST")
                .header("Access-Control-Request-Headers", "Content-Type"))
        .andExpect(status().isOk())
        .andExpect(header().string("Access-Control-Allow-Origin", origin))
        .andExpect(header().doesNotExist("Access-Control-Allow-Credentials"));

    String response =
        mvc.perform(
                post("/api/v1/auth/login")
                    .header("Origin", origin)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        mapper.writeValueAsString(
                            Map.of(
                                "email", "ADMIN@EXAMPLE.TEST", "password", "test-password-12345"))))
            .andExpect(status().isOk())
            .andExpect(header().string("Access-Control-Allow-Origin", origin))
            .andExpect(header().doesNotExist("Set-Cookie"))
            .andReturn()
            .getResponse()
            .getContentAsString();

    String token = mapper.readTree(response).get("accessToken").asString();
    mvc.perform(
            get("/api/v1/users/me")
                .header("Origin", origin)
                .header("Authorization", "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(header().string("Access-Control-Allow-Origin", origin))
        .andExpect(header().string("Access-Control-Expose-Headers", "X-Request-Id"))
        .andExpect(
            header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")))
        .andExpect(header().doesNotExist("Set-Cookie"))
        .andExpect(jsonPath("$.email").value("admin@example.test"));
  }

  @Test
  void healthIsPublicAndUnknownEndpointsAreDenied() throws Exception {
    mvc.perform(get("/actuator/health"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("UP"));
    mvc.perform(get("/api/v1/not-implemented").header("Authorization", "Bearer " + login()))
        .andExpect(status().isForbidden());
  }
}
