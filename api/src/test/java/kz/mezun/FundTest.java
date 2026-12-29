package kz.mezun;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class FundTest extends FlowTest {

  private static final Map<String, Object> HELP = Map.of("interested", true, "comment", "Помогу");
  private static final Map<String, Object> CANCEL = Map.of("interested", false);

  private TestSchool school;
  private TestSchool otherSchool;
  private Cookie superAdmin;
  private Cookie admin;

  @BeforeEach
  void setUp() throws Exception {
    school = school(organization());
    otherSchool = school(school.organizationId());
    superAdmin = login(superAdmin(school.organizationId()));
    admin = login(schoolAdmin(school));
  }

  @Test
  void onlyApprovedOfTheScopeSeeCampaigns() throws Exception {
    UUID own = create(admin, school.id());
    UUID common = create(superAdmin, school.organizationId());
    var approved = login(member(school.gen2024(), "approved"));
    var neighbour = login(member(otherSchool.gen2024(), "approved"));
    get(approved, "/campaigns").andExpect(jsonPath("$.total").value(2));
    get(neighbour, "/campaigns")
        .andExpect(jsonPath("$.total").value(1))
        .andExpect(jsonPath("$.items[0].id").value(common.toString()));
    get(neighbour, "/campaigns/" + own).andExpect(status().isNotFound());
    get(login(member(school(organization()).gen2024(), "approved")), "/campaigns/" + common)
        .andExpect(status().isNotFound());
    get(null, "/campaigns").andExpect(status().isUnauthorized());
    for (String status : List.of("pending", "rejected")) {
      var closed = login(member(school.gen2024(), status));
      get(closed, "/campaigns").andExpect(status().isForbidden());
      get(closed, "/campaigns/" + own).andExpect(status().isForbidden());
      put(closed, interest(own), HELP).andExpect(status().isForbidden());
    }
  }

  @Test
  void repeatedInterestIsNotDuplicated() throws Exception {
    UUID id = create(admin, school.id());
    var user = member(school.gen2024(), "approved");
    var session = login(user);
    put(session, interest(id), HELP)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.interested").value(true))
        .andExpect(jsonPath("$.interestedCount").value(1));
    put(session, interest(id), Map.of("interested", true, "comment", "Передумал"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.comment").value("Передумал"))
        .andExpect(jsonPath("$.interestedCount").value(1));
    var statuses =
        together(
            List.of(
                () -> put(session, interest(id), HELP).andReturn().getResponse().getStatus(),
                () -> put(session, interest(id), HELP).andReturn().getResponse().getStatus()));
    assertThat(statuses).containsOnly(200);
    assertThat(interests(user)).isEqualTo(1);
    for (int i = 0; i < 2; i++) {
      put(session, interest(id), CANCEL)
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.interested").value(false))
          .andExpect(jsonPath("$.interestedCount").value(0));
    }
    assertThat(interests(user)).isZero();
  }

  @Test
  void whoCanBeInterested() throws Exception {
    UUID id = create(admin, school.id());
    put(null, interest(id), HELP).andExpect(status().isUnauthorized());
    put(admin, interest(id), HELP).andExpect(status().isForbidden());
    put(login(member(otherSchool.gen2024(), "approved")), interest(id), HELP)
        .andExpect(status().isNotFound());
    var user = member(school.gen2024(), "approved");
    var session = login(user);
    put(session, interest(id), HELP).andExpect(status().isOk());
    // Завершённый проект новых откликов не принимает, но отозвать свой можно.
    patch(admin, "/admin/campaigns/" + id, body(null, 100, 0, true, null))
        .andExpect(status().isOk());
    put(session, interest(id), HELP)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("campaign_completed"));
    put(session, interest(id), CANCEL).andExpect(status().isOk());
  }

  @Test
  void blockedPersonIsNotAmongTheInterested() throws Exception {
    UUID id = create(admin, school.id());
    var user = member(school.gen2024(), "approved");
    var session = login(user);
    put(session, interest(id), HELP).andExpect(status().isOk());
    post(admin, "/admin/users/" + user.id() + "/block", null).andExpect(status().isNoContent());
    assertThat(interests(user)).isZero();
    put(session, interest(id), HELP).andExpect(status().isUnauthorized());
  }

  @Test
  void interestsAreForAdminsOfTheScopeOnly() throws Exception {
    UUID id = create(admin, school.id());
    UUID common = create(superAdmin, school.organizationId());
    var user = member(school.gen2024(), "approved");
    var session = login(user);
    put(session, interest(id), HELP).andExpect(status().isOk());
    for (var allowed : List.of(admin, superAdmin)) {
      String response =
          get(allowed, "/admin/campaigns/" + id + "/interests")
              .andExpect(status().isOk())
              .andExpect(jsonPath("$.total").value(1))
              .andExpect(jsonPath("$.items[0].fullName").value("Тест Тестов"))
              .andExpect(jsonPath("$.items[0].graduationYear").value(2024))
              .andExpect(jsonPath("$.items[0].comment").value("Помогу"))
              .andReturn()
              .getResponse()
              .getContentAsString();
      assertThat(response).doesNotContain(user.email());
    }
    String path = "/admin/campaigns/" + id + "/interests";
    get(null, path).andExpect(status().isUnauthorized());
    get(login(schoolAdmin(otherSchool)), path).andExpect(status().isNotFound());
    get(login(superAdmin(organization())), path).andExpect(status().isNotFound());
    get(session, path).andExpect(status().isForbidden());
    get(login(ambassador(school.gen2024())), path).andExpect(status().isForbidden());
    get(login(member(school.gen2024(), "pending")), path).andExpect(status().isForbidden());
    // Проект организации ведёт SUPER_ADMIN.
    get(admin, "/admin/campaigns/" + common + "/interests").andExpect(status().isNotFound());
  }

  @Test
  void onlyAdminsManageCampaigns() throws Exception {
    UUID id = create(admin, school.id());
    var otherAdmin = login(schoolAdmin(otherSchool));
    post(null, "/admin/campaigns", body(school.id(), 100, 0, false, null))
        .andExpect(status().isUnauthorized());
    for (var member :
        List.of(login(member(school.gen2024(), "approved")), login(ambassador(school.gen2024())))) {
      get(member, "/admin/campaigns").andExpect(status().isForbidden());
      post(member, "/admin/campaigns", body(school.id(), 100, 0, false, null))
          .andExpect(status().isForbidden());
    }
    post(otherAdmin, "/admin/campaigns", body(school.id(), 100, 0, false, null))
        .andExpect(status().isNotFound());
    post(admin, "/admin/campaigns", body(school.organizationId(), 100, 0, false, null))
        .andExpect(status().isNotFound());
    get(otherAdmin, "/admin/campaigns/" + id).andExpect(status().isNotFound());
    patch(otherAdmin, "/admin/campaigns/" + id, body(null, 100, 0, false, null))
        .andExpect(status().isNotFound());
    get(admin, "/admin/campaigns").andExpect(jsonPath("$.total").value(1));
  }

  @Test
  void raisedSumNeedsReportDate() throws Exception {
    post(admin, "/admin/campaigns", body(school.id(), 100, 50, false, null))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("report_date_required"));
    post(admin, "/admin/campaigns", body(school.id(), 100, 50, false, "2099-01-01"))
        .andExpect(jsonPath("$.code").value("report_date_in_future"));
    post(admin, "/admin/campaigns", body(school.id(), 0, 0, false, null))
        .andExpect(status().isBadRequest());
    // Собрать можно и больше цели.
    post(admin, "/admin/campaigns", body(school.id(), 100, 150, false, "2026-01-31"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.reportedAt").value("2026-01-31"));
  }

  private long interests(TestUser user) {
    return count("select count(*) from fund_interests where user_id = ?", user.id());
  }

  private static String interest(UUID id) {
    return "/campaigns/" + id + "/interest";
  }

  private UUID create(Cookie cookie, UUID scope) throws Exception {
    String response =
        post(cookie, "/admin/campaigns", body(scope, 100, 0, false, null))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    return UUID.fromString(JsonPath.read(response, "$.id"));
  }

  private static Map<String, Object> body(
      UUID scope, long goal, long raised, boolean completed, String reportedAt) {
    var body = new HashMap<String, Object>();
    if (scope != null) {
      body.put("scopeId", scope);
    }
    body.put("title", "Проект");
    body.put("description", "Описание");
    body.put("goalKzt", goal);
    body.put("raisedKzt", raised);
    body.put("completed", completed);
    body.put("reportedAt", reportedAt);
    return body;
  }
}
