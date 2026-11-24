package dev.gustavofranco.portfolio;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import dev.gustavofranco.portfolio.config.AdminBootstrap;
import dev.gustavofranco.portfolio.config.BootstrapProperties;
import dev.gustavofranco.portfolio.modules.accesscontrol.repository.RoleRepository;
import dev.gustavofranco.portfolio.modules.users.repository.UserRepository;
import jakarta.validation.Validator;
import java.nio.file.*;
import java.security.KeyPairGenerator;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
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
      "app.bootstrap.password=test-password-12345"
    })
@AutoConfigureMockMvc
class PortfolioApiApplicationTests {
  private static final String ROLE_ID = "10000000-0000-0000-0000-000000000001";
  private static final String PERMISSION_ID = "20000000-0000-0000-0000-000000000001";
  @Autowired MockMvc mvc;
  @Autowired JdbcTemplate jdbc;
  @Autowired ObjectMapper mapper;
  @Autowired AdminBootstrap bootstrap;
  @Autowired UserRepository users;
  @Autowired RoleRepository roles;
  @Autowired PasswordEncoder passwords;
  @Autowired Validator validator;
  @Autowired JwtEncoder encoder;

  @DynamicPropertySource
  static void keys(DynamicPropertyRegistry properties) throws Exception {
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
    jdbc.update("delete from user_roles");
    jdbc.update("delete from users");
    jdbc.update("delete from role_permissions");
    jdbc.update("delete from roles where code <> 'ADMIN'");
    jdbc.update("delete from permissions where code <> 'account:read'");
    jdbc.update(
        "insert into role_permissions(role_id, permission_id) values (?::uuid, ?::uuid)",
        ROLE_ID,
        PERMISSION_ID);
    bootstrap.run(new DefaultApplicationArguments());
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
