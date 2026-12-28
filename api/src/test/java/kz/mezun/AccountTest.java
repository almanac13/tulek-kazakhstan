package kz.mezun;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;

class AccountTest extends FlowTest {

  private TestSchool school;
  private String code;

  @BeforeEach
  void setUp() {
    school = school(organization());
    code = codeFor(school);
  }

  @Test
  void registrationBecomesPendingApplicationAfterEmailIsConfirmed() throws Exception {
    String email = unique("new") + "@mezun.example";
    post(null, "/auth/register", registration(email)).andExpect(status().isAccepted());
    var mail = mailTo(email);
    assertThat(mail.getText()).contains("http://web.test/ru/verify-email#token=");

    // До подтверждения нет ни пользователя, ни заявки.
    tryLogin(email, PASSWORD).andExpect(status().isUnauthorized());
    assertThat(usersWith(email)).isZero();

    var token = Map.of("token", tokenIn(mail));
    post(null, "/auth/verify-email", token).andExpect(status().isNoContent());
    var session = login(new TestUser(null, email));
    get(session, "/me")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.fullName").value("Новый Человек"))
        .andExpect(jsonPath("$.memberships[0].status").value("pending"))
        .andExpect(jsonPath("$.memberships[0].graduationYear").value(2024))
        .andExpect(jsonPath("$.memberships[0].mezunId").isEmpty())
        .andExpect(jsonPath("$.roles").isEmpty());
    assertThat(
            db.sql(
                    """
                    select count(*) from consents c join users u on u.id = c.user_id
                    where u.email = ? and c.text_version = 'draft-1'
                    """)
                .param(email)
                .query(Long.class)
                .single())
        .isEqualTo(2);

    // Ссылка одноразовая.
    post(null, "/auth/verify-email", token)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("link_invalid"));
  }

  @Test
  void expiredLinkDoesNotWork() throws Exception {
    String email = unique("late") + "@mezun.example";
    post(null, "/auth/register", registration(email));
    var token = Map.of("token", tokenIn(mailTo(email)));
    db.sql("update registrations set expires_at = now() where email = ?").param(email).update();
    post(null, "/auth/verify-email", token).andExpect(status().isBadRequest());
    assertThat(usersWith(email)).isZero();
  }

  @Test
  void strangerCannotPrepareAccountForSomeoneElsesEmail() throws Exception {
    String email = unique("victim") + "@mezun.example";
    var strangers = registration(email);
    strangers.put("password", "strangers-password");
    post(null, "/auth/register", strangers);
    mailTo(email);
    post(null, "/auth/register", registration(email));
    var token = Map.of("token", tokenIn(mailTo(email)));
    post(null, "/auth/verify-email", token).andExpect(status().isNoContent());

    tryLogin(email, "strangers-password").andExpect(status().isUnauthorized());
    tryLogin(email, PASSWORD).andExpect(status().isNoContent());
  }

  @Test
  void takenEmailIsNotRevealedByRegistration() throws Exception {
    var existing = member(school.gen2024(), "approved");
    String fresh = unique("fresh") + "@mezun.example";
    var forTaken = result(registration(existing.email().toUpperCase()));
    var forFresh = result(registration(fresh));
    assertThat(forTaken.getStatus()).isEqualTo(forFresh.getStatus()).isEqualTo(202);
    assertThat(forTaken.getContentAsString()).isEqualTo(forFresh.getContentAsString()).isEmpty();
    assertThat(mailTo(existing.email()).getText()).doesNotContain("#token=");
  }

  @Test
  void registrationChecksCodeAgain() throws Exception {
    String email = unique("late") + "@mezun.example";
    var body = registration(email);
    codeFor(school); // Прежний код отозван.
    post(null, "/auth/register", body)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("access_code_invalid"));
  }

  @Test
  void registrationValidatesInput() throws Exception {
    for (var wrong :
        Map.of(
                "password",
                (Object) "short-pwd",
                "adult",
                false,
                "consent",
                false,
                "email",
                "not-an-email",
                "fullName",
                " ",
                "graduationYear",
                1999)
            .entrySet()) {
      var body = registration(unique("bad") + "@mezun.example");
      body.put(wrong.getKey(), wrong.getValue());
      post(null, "/auth/register", body).andExpect(status().isBadRequest());
    }
    var outdated = registration(unique("bad") + "@mezun.example");
    outdated.put("consentVersion", "old");
    post(null, "/auth/register", outdated).andExpect(status().isConflict());
  }

  @Test
  void unknownEmailAndWrongPasswordAnswerTheSame() throws Exception {
    var user = member(school.gen2024(), "approved");
    var wrong = tryLogin(user.email(), "wrong-password").andReturn().getResponse();
    var unknown = tryLogin("nobody@mezun.example", "wrong-password").andReturn().getResponse();
    assertThat(wrong.getStatus()).isEqualTo(unknown.getStatus()).isEqualTo(401);
    assertThat(wrong.getContentAsString()).isEqualTo(unknown.getContentAsString());
  }

  @Test
  void loginIsLimitedPerEmail() throws Exception {
    var user = member(school.gen2024(), "approved");
    for (int i = 0; i < 10; i++) {
      newAddress();
      tryLogin(user.email(), "wrong-password").andExpect(status().isUnauthorized());
    }
    tryLogin(user.email(), PASSWORD).andExpect(status().isTooManyRequests());
  }

  @Test
  void sessionCookieIsProtected() throws Exception {
    var cookie = login(user());
    assertThat(cookie.isHttpOnly()).isTrue();
    assertThat(cookie.getSecure()).isTrue();
    assertThat(cookie.getAttribute("SameSite")).isEqualTo("Lax");
  }

  @Test
  void loginReplacesSessionAndLogoutEndsIt() throws Exception {
    var user = user();
    var first = login(user);
    var second =
        post(first, "/auth/login", Map.of("email", user.email(), "password", PASSWORD))
            .andReturn()
            .getResponse()
            .getCookie("MEZUN_SESSION");
    assertThat(second.getValue()).isNotEqualTo(first.getValue());
    get(first, "/me").andExpect(status().isUnauthorized());
    get(second, "/me").andExpect(status().isOk());

    post(second, "/auth/logout", null).andExpect(status().isNoContent());
    get(second, "/me").andExpect(status().isUnauthorized());
  }

  @Test
  void passwordResetEndsSessionsAndWorksOnce() throws Exception {
    var user = member(school.gen2024(), "approved");
    var session = login(user);
    post(null, "/auth/password/forgot", Map.of("email", user.email(), "locale", "kk"))
        .andExpect(status().isAccepted());
    var mail = mailTo(user.email());
    assertThat(mail.getText()).contains("/kk/reset-password#token=");
    var body = Map.of("token", tokenIn(mail), "password", "another-password-2");
    post(null, "/auth/password/reset", body).andExpect(status().isNoContent());

    get(session, "/me").andExpect(status().isUnauthorized());
    tryLogin(user.email(), PASSWORD).andExpect(status().isUnauthorized());
    tryLogin(user.email(), "another-password-2").andExpect(status().isNoContent());
    post(null, "/auth/password/reset", body).andExpect(status().isBadRequest());
  }

  @Test
  void forgottenPasswordDoesNotRevealEmail() throws Exception {
    var unknown =
        post(
                null,
                "/auth/password/forgot",
                Map.of("email", unique("nobody") + "@mezun.example", "locale", "ru"))
            .andReturn()
            .getResponse();
    assertThat(unknown.getStatus()).isEqualTo(202);
    assertThat(unknown.getContentAsString()).isEmpty();
  }

  @Test
  void mailsToOneAddressAreLimited() throws Exception {
    var body = Map.of("email", unique("nobody") + "@mezun.example", "locale", "ru");
    for (int i = 0; i < 5; i++) {
      post(null, "/auth/password/forgot", body).andExpect(status().isAccepted());
    }
    post(null, "/auth/password/forgot", body).andExpect(status().isTooManyRequests());
  }

  private Map<String, Object> registration(String email) {
    var body = new HashMap<String, Object>();
    body.put("code", code);
    body.put("email", email);
    body.put("password", PASSWORD);
    body.put("fullName", "Новый Человек");
    body.put("graduationYear", 2024);
    body.put("className", "11A");
    body.put("adult", true);
    body.put("consent", true);
    body.put("consentVersion", "draft-1");
    body.put("locale", "ru");
    return body;
  }

  private MockHttpServletResponse result(Map<String, Object> registration) throws Exception {
    return post(null, "/auth/register", registration).andReturn().getResponse();
  }

  private long usersWith(String email) {
    return db.sql("select count(*) from users where lower(email) = lower(?)")
        .param(email)
        .query(Long.class)
        .single();
  }
}
