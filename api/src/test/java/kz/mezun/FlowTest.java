package kz.mezun;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import jakarta.servlet.http.Cookie;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import kz.mezun.organization.AccessCodes;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.containers.GenericContainer;
import software.amazon.awssdk.services.s3.S3Client;
import tools.jackson.databind.json.JsonMapper;

/**
 * Основа сквозных тестов API: настоящая база, фильтры безопасности и сессии. Данные фиксируются,
 * поэтому у каждого теста свои лицеи, email и IP.
 */
// Настоящий сервер нужен, чтобы применились настройки cookie сессии.
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Import({PostgresTestConfiguration.class, FlowTest.FlowConfiguration.class})
abstract class FlowTest {

  static final String PASSWORD = "correct-horse-1";
  private static final AtomicInteger SEQUENCE = new AtomicInteger();
  private static String passwordHash;

  @Autowired MockMvc mvc;
  @Autowired JdbcClient db;
  @Autowired AccessCodes codes;
  @Autowired JsonMapper json;
  @Autowired private PasswordEncoder passwords;
  @Autowired private RecordingMailSender mail;

  /** Лицей с двумя выпусками, 2023 и 2024. */
  record TestSchool(UUID id, UUID organizationId, String prefix, UUID gen2023, UUID gen2024) {}

  record TestUser(UUID id, String email) {}

  String address;

  @BeforeEach
  void newAddress() {
    int n = SEQUENCE.incrementAndGet();
    address = "10.%d.%d.%d".formatted(n >> 16 & 255, n >> 8 & 255, n & 255);
  }

  static String unique(String name) {
    return name + SEQUENCE.incrementAndGet();
  }

  UUID organization() {
    return id(
        "insert into organizations (name, domain) values ('Org', ?) returning id",
        unique("org") + ".example");
  }

  TestSchool school(UUID organizationId) {
    int n = SEQUENCE.incrementAndGet();
    String prefix =
        "" + (char) ('A' + n / 676 % 26) + (char) ('A' + n / 26 % 26) + (char) ('A' + n % 26);
    UUID id =
        id(
            """
            insert into schools (organization_id, name, city, prefix)
            values (?, 'Лицей ' || ?, 'Город', ?) returning id
            """,
            organizationId,
            prefix,
            prefix);
    return new TestSchool(id, organizationId, prefix, generation(id, 2023), generation(id, 2024));
  }

  private UUID generation(UUID school, int year) {
    return id(
        "insert into generations (school_id, graduation_year) values (?, ?) returning id",
        school,
        year);
  }

  String codeFor(TestSchool school) {
    return codes.rotate(school.id(), Duration.ofDays(1)).code();
  }

  TestUser user() {
    if (passwordHash == null) {
      passwordHash = passwords.encode(PASSWORD);
    }
    String email = unique("user") + "@mezun.example";
    UUID id =
        id(
            """
            insert into users (email, password_hash, email_verified_at)
            values (?, ?, now()) returning id
            """,
            email,
            passwordHash);
    db.sql("insert into profiles (user_id, full_name) values (?, 'Тест Тестов')")
        .param(id)
        .update();
    return new TestUser(id, email);
  }

  /** Пользователь с членством в нужном состоянии. */
  TestUser member(UUID generation, String status) {
    TestUser user = user();
    boolean numbered = status.equals("approved") || status.equals("blocked");
    db.sql(
            """
            insert into memberships
                (user_id, generation_id, status, mezun_id, reviewed_at, rejection_reason)
            values (:user, :generation, :status, cast(:mezunId as text),
                case when :status <> 'pending' then now() end,
                case when :status = 'rejected' then 'Причина' end)
            """)
        .param("user", user.id())
        .param("generation", generation)
        .param("status", status)
        .param("mezunId", numbered ? "TEST-2000-%06d".formatted(SEQUENCE.incrementAndGet()) : null)
        .update();
    return user;
  }

  void grant(TestUser user, String role, String scopeType, UUID scopeId) {
    db.sql(
            """
            insert into role_assignments (user_id, role, scope_type, scope_id, granted_by)
            values (?, ?, ?, ?, ?)
            """)
        .params(user.id(), role, scopeType, scopeId, user().id())
        .update();
  }

  TestUser ambassador(UUID generation) {
    TestUser user = member(generation, "approved");
    grant(user, "AMBASSADOR", "generation", generation);
    return user;
  }

  /** Сотрудник без членства. */
  TestUser schoolAdmin(TestSchool school) {
    TestUser user = user();
    grant(user, "SCHOOL_ADMIN", "school", school.id());
    return user;
  }

  TestUser superAdmin(UUID organization) {
    TestUser user = user();
    grant(user, "SUPER_ADMIN", "organization", organization);
    return user;
  }

  UUID membershipOf(TestUser user) {
    return id("select id from memberships where user_id = ?", user.id());
  }

  String statusOf(TestUser user) {
    return db.sql("select status from memberships where user_id = ?")
        .param(user.id())
        .query(String.class)
        .single();
  }

  UUID id(String sql, Object... params) {
    return db.sql(sql).params(params).query(UUID.class).single();
  }

  Cookie login(TestUser user) throws Exception {
    var response = tryLogin(user.email(), PASSWORD).andReturn().getResponse();
    assertThat(response.getStatus()).isEqualTo(204);
    return response.getCookie("MEZUN_SESSION");
  }

  ResultActions tryLogin(String email, String password) throws Exception {
    return post(null, "/auth/login", Map.of("email", email, "password", password));
  }

  ResultActions get(Cookie session, String path) throws Exception {
    return send(HttpMethod.GET, session, path, null);
  }

  ResultActions post(Cookie session, String path, Object body) throws Exception {
    return send(HttpMethod.POST, session, path, body);
  }

  ResultActions patch(Cookie session, String path, Object body) throws Exception {
    return send(HttpMethod.PATCH, session, path, body);
  }

  ResultActions put(Cookie session, String path, Object body) throws Exception {
    return send(HttpMethod.PUT, session, path, body);
  }

  ResultActions delete(Cookie session, String path, Object body) throws Exception {
    return send(HttpMethod.DELETE, session, path, body);
  }

  ResultActions uploadPhoto(Cookie session, String fileName, byte[] content) throws Exception {
    var request = multipart(HttpMethod.PUT, "/api/v1/me/photo");
    request.file(new MockMultipartFile("file", fileName, "image/jpeg", content)).with(csrf());
    if (session != null) {
      request.cookie(session);
    }
    return mvc.perform(request);
  }

  static byte[] photo(String name) throws IOException {
    return new ClassPathResource("photos/" + name).getContentAsByteArray();
  }

  private ResultActions send(HttpMethod method, Cookie session, String path, Object body)
      throws Exception {
    String from = address;
    var request =
        request(method, "/api/v1" + path)
            .with(csrf())
            .with(r -> {
              r.setRemoteAddr(from);
              return r;
            });
    if (session != null) {
      request.cookie(session);
    }
    if (body != null) {
      request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
    }
    return mvc.perform(request);
  }

  /** Ждёт письмо на этот адрес: почта уходит в другом потоке. */
  SimpleMailMessage mailTo(String email) throws InterruptedException {
    Instant deadline = Instant.now().plusSeconds(10);
    while (Instant.now().isBefore(deadline)) {
      SimpleMailMessage message = mail.sent.poll(200, TimeUnit.MILLISECONDS);
      if (message != null && message.getTo() != null && email.equals(message.getTo()[0])) {
        return message;
      }
    }
    throw new AssertionError("No mail for the expected address");
  }

  static String tokenIn(SimpleMailMessage message) {
    String text = String.valueOf(message.getText());
    return text.substring(text.indexOf("#token=") + 7).split("\\s")[0];
  }

  /** Запускает действия одновременно и возвращает их результаты. */
  static List<Integer> together(List<Callable<Integer>> actions) throws Exception {
    var start = new CountDownLatch(1);
    try (var pool = Executors.newFixedThreadPool(actions.size())) {
      List<Future<Integer>> futures = new ArrayList<>();
      for (var action : actions) {
        futures.add(
            pool.submit(() -> {
              start.await();
              return action.call();
            }));
      }
      start.countDown();
      var results = new ArrayList<Integer>();
      for (var future : futures) {
        results.add(future.get());
      }
      return results;
    }
  }

  long count(String sql, Object... params) {
    return db.sql(sql).params(params).query(Long.class).single();
  }

  @TestConfiguration(proxyBeanMethods = false)
  static class FlowConfiguration {

    private static final String KEY = "test-access";
    private static final String SECRET = "test-secret-key";

    /** Тот же SeaweedFS, что и в infra/compose.yaml. Бакет создаёт тест. */
    @Bean
    GenericContainer<?> storage() {
      return new GenericContainer<>("chrislusf/seaweedfs:4.59")
          .withCommand("server", "-dir=/data", "-ip.bind=0.0.0.0", "-s3", "-s3.port=8333")
          .withEnv("AWS_ACCESS_KEY_ID", KEY)
          .withEnv("AWS_SECRET_ACCESS_KEY", SECRET)
          .withExposedPorts(8333);
    }

    @Bean
    DynamicPropertyRegistrar storageProperties(GenericContainer<?> storage) {
      return registry ->
          registry.add(
              "mezun.storage.endpoint",
              () -> "http://" + storage.getHost() + ":" + storage.getMappedPort(8333));
    }

    @Bean
    ApplicationRunner bucket(S3Client s3) {
      return args ->
          Awaitility.await()
              .atMost(Duration.ofSeconds(60))
              .ignoreExceptions()
              .until(() -> s3.createBucket(b -> b.bucket("mezun-test")) != null);
    }

    @Bean
    @Primary
    RecordingMailSender recordingMailSender() {
      return new RecordingMailSender();
    }
  }

  static class RecordingMailSender extends JavaMailSenderImpl implements JavaMailSender {

    final BlockingQueue<SimpleMailMessage> sent = new LinkedBlockingQueue<>();

    @Override
    public void send(SimpleMailMessage message) {
      sent.add(message);
    }
  }
}
