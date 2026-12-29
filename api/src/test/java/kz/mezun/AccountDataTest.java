package kz.mezun;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.Cookie;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AccountDataTest extends FlowTest {

  private static final Map<String, String> CONFIRM = Map.of("password", PASSWORD);

  private TestSchool school;

  @BeforeEach
  void setUp() {
    school = school(organization());
  }

  @Test
  void exportContainsOwnData() throws Exception {
    get(null, "/me/export").andExpect(status().isUnauthorized());
    var user = ambassador(school.gen2024());
    consent(user);
    var session = login(user);
    uploadPhoto(session, "me.jpg", photo("phone.jpg"));
    get(session, "/me/export")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.email").value(user.email()))
        .andExpect(jsonPath("$.consents[0].version").value("draft-1"))
        .andExpect(jsonPath("$.profile.fullName").value("Тест Тестов"))
        .andExpect(jsonPath("$.profile.photoJpegBase64").isNotEmpty())
        .andExpect(jsonPath("$.membership.memberships[0].status").value("approved"))
        .andExpect(jsonPath("$.membership.roles[0].role").value("AMBASSADOR"));
  }

  @Test
  void deletedAccountCannotLogInAndLeavesNoData() throws Exception {
    var user = ambassador(school.gen2024());
    consent(user);
    var phone = login(user);
    var laptop = login(user);
    uploadPhoto(phone, "me.jpg", photo("phone.jpg"));
    post(null, "/auth/password/forgot", Map.of("email", user.email(), "locale", "ru"));
    db.sql(
            """
            insert into achievements (organization_id, user_id, category, year, title)
            values (?, ?, 'sport', 2024, 'Кубок')
            """)
        .params(school.organizationId(), user.id())
        .update();
    var reported = member(school.gen2024(), "approved");
    report(phone, reported);
    report(login(reported), user);
    // Решение, которое принял этот человек, остаётся у другого.
    var other = member(school.gen2024(), "pending");
    post(
            phone,
            "/admin/memberships/" + membershipOf(other) + "/decision",
            Map.of("decision", "approve"))
        .andExpect(status().isOk());

    delete(phone, "/me", CONFIRM).andExpect(status().isNoContent());

    get(phone, "/me").andExpect(status().isUnauthorized());
    get(laptop, "/me").andExpect(status().isUnauthorized());
    tryLogin(user.email(), PASSWORD).andExpect(status().isUnauthorized());
    assertThat(statusOf(other)).isEqualTo("approved");
    for (var column : columnsReferencingUsers()) {
      assertThat(
              count(
                  "select count(*) from " + column[0] + " where " + column[1] + " = ?", user.id()))
          .as(column[0])
          .isZero();
    }
    assertThat(count("select count(*) from users where id = ?", user.id())).isZero();
    Awaitility.await()
        .atMost(Duration.ofSeconds(10))
        .until(() -> count("select count(*) from files where orphaned_at is not null") == 0);
  }

  @Test
  void deletionNeedsPassword() throws Exception {
    delete(null, "/me", CONFIRM).andExpect(status().isUnauthorized());
    var user = member(school.gen2024(), "pending");
    var session = login(user);
    delete(session, "/me", Map.of("password", "wrong-password"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("bad_credentials"));
    get(session, "/me").andExpect(status().isOk());
  }

  @Test
  void lastSuperAdminCannotLeave() throws Exception {
    var first = superAdmin(school.organizationId());
    delete(login(first), "/me", CONFIRM)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("last_super_admin"));
    superAdmin(school.organizationId());
    delete(login(first), "/me", CONFIRM).andExpect(status().isNoContent());
  }

  @Test
  void twoLastSuperAdminsCannotLeaveTogether() throws Exception {
    var first = login(superAdmin(school.organizationId()));
    var second = login(superAdmin(school.organizationId()));
    var statuses =
        together(
            List.of(
                () -> delete(first, "/me", CONFIRM).andReturn().getResponse().getStatus(),
                () -> delete(second, "/me", CONFIRM).andReturn().getResponse().getStatus()));
    assertThat(statuses).containsExactlyInAnyOrder(204, 409);
  }

  private void report(Cookie session, TestUser target) throws Exception {
    post(
            session,
            "/reports",
            Map.of("targetType", "user", "targetId", target.id(), "reason", "spam"))
        .andExpect(status().isNoContent());
  }

  private void consent(TestUser user) {
    db.sql(
            """
            insert into consents (user_id, consent_type, text_version)
            values (?, 'personal_data', 'draft-1')
            """)
        .param(user.id())
        .update();
  }

  /** Новая таблица со ссылкой на users попадёт сюда сама, и тест напомнит про удаление. */
  private List<String[]> columnsReferencingUsers() {
    var columns =
        db.sql(
                """
                select c.conrelid::regclass::text as table_name, a.attname
                from pg_constraint c
                join pg_attribute a on a.attrelid = c.conrelid and a.attnum = any(c.conkey)
                where c.contype = 'f' and c.confrelid = 'users'::regclass
                """)
            .query((rs, row) -> new String[] {rs.getString(1), rs.getString(2)})
            .list();
    assertThat(columns).hasSizeGreaterThan(4);
    return columns;
  }
}
