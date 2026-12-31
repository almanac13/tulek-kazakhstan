package kz.mezun;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/** Проверки безопасности, общие для всех маршрутов. Права по ролям смотрит AccessMatrixTest. */
@ExtendWith(OutputCaptureExtension.class)
class SecurityTest extends FlowTest {

  private static final Pattern VARIABLE = Pattern.compile("\\{\\w+}");

  @Autowired
  @Qualifier("requestMappingHandlerMapping")
  RequestMappingHandlerMapping mappings;

  private TestSchool school;
  private TestUser person;
  private Cookie session;

  @BeforeEach
  void setUp() throws Exception {
    school = school(organization());
    person = member(school.gen2024(), "approved");
    session = login(person);
  }

  @Test
  void everyChangingRouteNeedsACsrfToken() throws Exception {
    int checked = 0;
    for (var info : mappings.getHandlerMethods().keySet()) {
      for (RequestMethod method : info.getMethodsCondition().getMethods()) {
        for (String pattern : info.getPatternValues()) {
          if (method == RequestMethod.GET || !pattern.startsWith("/api/v1/")) {
            continue;
          }
          String path = VARIABLE.matcher(pattern).replaceAll(UUID.randomUUID().toString());
          mvc.perform(request(HttpMethod.valueOf(method.name()), path).cookie(session))
              .andExpect(status().isForbidden())
              .andExpect(jsonPath("$.code").doesNotExist());
          mvc.perform(
                  request(HttpMethod.valueOf(method.name()), path)
                      .cookie(session)
                      .with(csrf().useInvalidToken().asHeader()))
              .andExpect(status().isForbidden())
              .andExpect(jsonPath("$.code").doesNotExist());
          checked++;
        }
      }
    }
    assertThat(checked).isGreaterThan(30);
  }

  /** Разметку экранирует web, api отдаёт её как JSON и запрещает угадывать тип. */
  @Test
  void markupStaysText() throws Exception {
    String script = "<script>alert(1)</script>";
    patch(session, "/me/profile", profile(script, script)).andExpect(status().isOk());
    get(session, "/alumni/" + person.id())
        .andExpect(status().isOk())
        .andExpect(content().contentType(MediaType.APPLICATION_JSON))
        .andExpect(header().string("X-Content-Type-Options", "nosniff"))
        .andExpect(
            header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")))
        .andExpect(jsonPath("$.fullName").value(script));
    for (String link : List.of("javascript:alert(1)", "data:text/html,x", " JaVaScRiPt:alert(1)")) {
      post(
              session,
              "/achievements",
              Map.of("category", "sport", "year", 2024, "title", "Т", "url", link))
          .andExpect(status().isBadRequest());
    }
  }

  /** PostgreSQL не хранит нулевой символ. Это ошибка ввода, а не сервера. */
  @Test
  void nulCharacterIsABadRequest() throws Exception {
    String nul = "а\u0000б";
    patch(session, "/me/profile", profile(nul, "Т")).andExpect(status().isBadRequest());
    post(session, "/achievements", Map.of("category", "sport", "year", 2024, "title", nul))
        .andExpect(status().isBadRequest());
    var encoded = URI.create("/api/v1/schools/" + school.id() + "/alumni?q=a%00b");
    mvc.perform(request(HttpMethod.GET, encoded).cookie(session))
        .andExpect(status().isBadRequest());
    tryLogin("a\u0000@mezun.example", PASSWORD).andExpect(status().isBadRequest());
  }

  @Test
  void photoUploadsAreLimited() throws Exception {
    for (int i = 0; i < 20; i++) {
      uploadPhoto(session, "x.jpg", new byte[] {1}).andExpect(status().isBadRequest());
    }
    uploadPhoto(session, "x.jpg", photo("phone.jpg"))
        .andExpect(status().isTooManyRequests())
        .andExpect(header().exists("Retry-After"));
    uploadPhoto(login(member(school.gen2024(), "approved")), "x.jpg", photo("phone.jpg"))
        .andExpect(status().isNoContent());
  }

  @Test
  void personalDataAndSecretsStayOutOfTheLog(CapturedOutput log) throws Exception {
    String email = unique("secret-person") + "@mezun.example";
    String code = codeFor(school);
    post(null, "/auth/register", registration(code, email)).andExpect(status().isAccepted());
    String token = tokenIn(mailTo(email));
    // Две ссылки одного человека сразу: победит одна, вторую остановит уникальность email.
    post(null, "/auth/register", registration(code, email)).andExpect(status().isAccepted());
    String second = tokenIn(mailTo(email));
    List<Callable<Integer>> confirmations = new ArrayList<>();
    for (String t : List.of(token, second)) {
      confirmations.add(() ->
          post(null, "/auth/verify-email", Map.of("token", t))
              .andReturn()
              .getResponse()
              .getStatus());
    }
    together(confirmations);
    tryLogin(email, "wrong-password-77").andExpect(status().isUnauthorized());
    tryLogin(email, PASSWORD).andExpect(status().isNoContent());
    // База отвергает строку и повторяет её в тексте ошибки.
    try {
      db.sql("insert into users (email, password_hash) values (?, 'x')").param(email).update();
    } catch (RuntimeException expected) {
      assertThat(expected).hasMessageNotContaining(email);
    }
    assertThat(log.getAll())
        .doesNotContain(
            email, code, token, second, PASSWORD, "wrong-password-77", session.getValue());
  }

  /** Встреча в лицее: все входят сразу и через один общий адрес. */
  @Test
  void manyPeopleSignInAtOnceFromOneAddress() throws Exception {
    List<Callable<Integer>> logins = new ArrayList<>();
    for (int i = 0; i < 120; i++) {
      var email = user().email();
      logins.add(() -> tryLogin(email, PASSWORD).andReturn().getResponse().getStatus());
    }
    assertThat(together(logins)).containsOnly(204);
  }

  @Test
  void parallelGuessesStillHitTheLimit() throws Exception {
    List<Callable<Integer>> guesses = new ArrayList<>();
    for (int i = 0; i < 40; i++) {
      guesses.add(() -> tryLogin(person.email(), "wrong").andReturn().getResponse().getStatus());
    }
    var statuses = together(guesses);
    assertThat(statuses).containsOnly(401, 429);
    assertThat(statuses.stream().filter(status -> status == 401)).hasSize(10);
  }

  @Test
  void malformedRequestsAreClientErrors() throws Exception {
    get(session, "/alumni/not-a-uuid").andExpect(status().isBadRequest());
    get(session, "/news?page=-1").andExpect(status().isBadRequest());
    get(session, "/news?size=1000000").andExpect(status().isBadRequest());
    get(session, "/events?scope=nonsense").andExpect(status().isBadRequest());
    String error =
        mvc.perform(
                request(HttpMethod.POST, "/api/v1/achievements")
                    .cookie(session)
                    .with(csrf())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"category\": \"nonsense\"}"))
            .andExpect(status().isBadRequest())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(error).doesNotContain("kz.mezun", "Exception");
    assertThat((Integer) JsonPath.read(error, "$.status")).isEqualTo(400);
  }

  private static Map<String, Object> profile(String fullName, String about) {
    return Map.of(
        "fullName",
        fullName,
        "about",
        about,
        "skills",
        List.of(),
        "showPhone",
        false,
        "showEmail",
        false,
        "showCity",
        false);
  }

  private static Map<String, Object> registration(String code, String email) {
    return Map.of(
        "code",
        code,
        "email",
        email,
        "password",
        PASSWORD,
        "fullName",
        "Тест Тестов",
        "graduationYear",
        2024,
        "adult",
        true,
        "consent",
        true,
        "consentVersion",
        "draft-1",
        "locale",
        "ru");
  }
}
