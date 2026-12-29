package kz.mezun;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.Cookie;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

class ReportTest extends FlowTest {

  private TestSchool school;
  private TestSchool otherSchool;
  private Cookie admin;
  private TestUser target;
  private Cookie reporter;

  @BeforeEach
  void setUp() throws Exception {
    school = school(organization());
    otherSchool = school(school.organizationId());
    admin = login(schoolAdmin(school));
    target = member(school.gen2024(), "approved");
    reporter = login(member(school.gen2023(), "approved"));
  }

  @Test
  void reportReachesAdminOfTheTargetWithoutReporter() throws Exception {
    var author = member(school.gen2024(), "approved");
    var session = login(author);
    report(session, "user", target.id()).andExpect(status().isNoContent());
    // Повторная жалоба, пока первая не разобрана, не добавляется.
    report(session, "user", target.id()).andExpect(status().isNoContent());
    for (var allowed : List.of(admin, login(superAdmin(school.organizationId())))) {
      String response =
          get(allowed, "/admin/reports")
              .andExpect(status().isOk())
              .andExpect(jsonPath("$.total").value(1))
              .andExpect(jsonPath("$.items[0].targetUserId").value(target.id().toString()))
              .andExpect(jsonPath("$.items[0].comment").value("Текст жалобы"))
              .andReturn()
              .getResponse()
              .getContentAsString();
      assertThat(response).doesNotContain(author.id().toString()).doesNotContain(author.email());
    }
    get(login(schoolAdmin(otherSchool)), "/admin/reports").andExpect(jsonPath("$.total").value(0));
    get(null, "/admin/reports").andExpect(status().isUnauthorized());
    get(session, "/admin/reports").andExpect(status().isForbidden());
    get(login(ambassador(school.gen2024())), "/admin/reports").andExpect(status().isForbidden());
    get(login(member(school.gen2024(), "pending")), "/admin/reports")
        .andExpect(status().isForbidden());
  }

  @Test
  void onlyWhatIsVisibleCanBeReported() throws Exception {
    UUID achievement = achievement(target);
    report(null, "user", target.id()).andExpect(status().isUnauthorized());
    report(login(member(otherSchool.gen2024(), "approved")), "user", target.id())
        .andExpect(status().isNotFound());
    report(login(member(otherSchool.gen2024(), "approved")), "achievement", achievement)
        .andExpect(status().isNotFound());
    report(login(member(school.gen2024(), "pending")), "user", target.id())
        .andExpect(status().isNotFound());
    report(login(target), "user", target.id()).andExpect(status().isConflict());
    report(login(target), "achievement", achievement).andExpect(status().isConflict());
    report(reporter, "achievement", achievement).andExpect(status().isNoContent());
    get(admin, "/admin/reports")
        .andExpect(jsonPath("$.items[0].achievementTitle").value("Кубок"))
        .andExpect(jsonPath("$.items[0].achievementHidden").value(false));
    db.sql("update achievements set hidden_at = now() where id = ?").param(achievement).update();
    report(login(member(school.gen2024(), "approved")), "achievement", achievement)
        .andExpect(status().isNotFound());
    report(reporter, "user", UUID.randomUUID()).andExpect(status().isNotFound());
    report(reporter, "news", target.id()).andExpect(status().isBadRequest());
  }

  @Test
  void resolvesOnce() throws Exception {
    report(reporter, "user", target.id());
    UUID id = id("select id from reports where target_user_id = ?", target.id());
    resolve(null, id).andExpect(status().isUnauthorized());
    resolve(reporter, id).andExpect(status().isForbidden());
    resolve(login(ambassador(school.gen2024())), id).andExpect(status().isForbidden());
    resolve(login(schoolAdmin(otherSchool)), id).andExpect(status().isNotFound());
    resolve(admin, id).andExpect(status().isNoContent());
    resolve(admin, id)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("report_resolved"));
    get(admin, "/admin/reports").andExpect(jsonPath("$.total").value(0));
    get(admin, "/admin/reports?open=false")
        .andExpect(jsonPath("$.items[0].status").value("accepted"));
    // После разбора можно пожаловаться снова.
    report(reporter, "user", target.id()).andExpect(status().isNoContent());
    get(admin, "/admin/reports").andExpect(jsonPath("$.total").value(1));
  }

  @Test
  void adminDoesNotSeeReportsAboutThemself() throws Exception {
    grant(target, "SCHOOL_ADMIN", "school", school.id());
    report(reporter, "user", target.id()).andExpect(status().isNoContent());
    UUID id = id("select id from reports where target_user_id = ?", target.id());
    var session = login(target);
    get(session, "/admin/reports").andExpect(jsonPath("$.total").value(0));
    resolve(session, id).andExpect(status().isNotFound());
    get(admin, "/admin/reports").andExpect(jsonPath("$.total").value(1));
  }

  @Test
  void tooManyReportsAreStopped() throws Exception {
    for (int i = 0; i < 20; i++) {
      report(reporter, "user", target.id()).andExpect(status().isNoContent());
    }
    report(reporter, "user", target.id()).andExpect(status().isTooManyRequests());
  }

  private UUID achievement(TestUser user) {
    return id(
        """
        insert into achievements (organization_id, user_id, category, year, title)
        values (?, ?, 'sport', 2024, 'Кубок') returning id
        """,
        school.organizationId(),
        user.id());
  }

  private ResultActions report(Cookie cookie, String type, UUID id) throws Exception {
    return post(
        cookie,
        "/reports",
        Map.of(
            "targetType", type, "targetId", id, "reason", "offensive", "comment", "Текст жалобы"));
  }

  private ResultActions resolve(Cookie cookie, UUID id) throws Exception {
    return post(cookie, "/admin/reports/" + id + "/resolve", Map.of("accepted", true));
  }
}
