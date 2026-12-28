package kz.mezun;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.Cookie;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AlumniTest extends FlowTest {

  private TestSchool school;
  private TestUser alumnus;
  private Cookie viewer;

  @BeforeEach
  void setUp() throws Exception {
    school = school(organization());
    alumnus = member(school.gen2024(), "approved");
    viewer = login(member(school.gen2023(), "approved"));
  }

  @Test
  void hiddenFieldsAreAbsentFromResponses() throws Exception {
    fill(alumnus, false, false, false);
    String card = body(viewer, "/alumni/" + alumnus.id());
    String list = body(viewer, list("year=2024"));
    for (String response : List.of(card, list)) {
      assertThat(response)
          .contains("Врач")
          .doesNotContain("Шымкент", "+7 700", alumnus.email())
          .doesNotContain("\"city\"", "\"phone\"", "\"email\"");
    }
  }

  @Test
  void everyFieldIsOpenedSeparately() throws Exception {
    for (int open = 0; open < 3; open++) {
      fill(alumnus, open == 0, open == 1, open == 2);
      String card = body(viewer, "/alumni/" + alumnus.id());
      assertThat(card.contains("+7 700 000 00 00")).isEqualTo(open == 0);
      assertThat(card.contains(alumnus.email())).isEqualTo(open == 1);
      assertThat(card.contains("Шымкент")).isEqualTo(open == 2);
    }
  }

  @Test
  void hiddenCityCannotBeGuessedBySearch() throws Exception {
    fill(alumnus, false, false, false);
    for (String attempt : List.of("city=Шымкент", "q=Шымкент", "q=шым", "q=700", "q=" + "user")) {
      expectTotal(attempt, 0);
    }
    fill(alumnus, false, false, true);
    expectTotal("city=шымкент", 1);
    expectTotal("q=ШЫМ", 1);
  }

  @Test
  void searchAndFilters() throws Exception {
    fill(alumnus, false, false, true);
    expectTotal("", 2);
    expectTotal("q=АЙГЕРІМ ӘБ", 1);
    expectTotal("q=врач", 1);
    expectTotal("q=%25", 0);
    expectTotal("q=_", 0);
    expectTotal("industry=medicine", 1);
    expectTotal("industry=it", 0);
    expectTotal("skill=хирургия", 1);
    expectTotal("skill=хирург", 0);
    expectTotal("year=2024", 1);
    expectTotal("year=2024&industry=medicine&city=Шымкент&skill=Хирургия&q=айгерім", 1);
    expectTotal("year=1999", 0);
    get(viewer, list("industry=nonsense")).andExpect(status().isBadRequest());
  }

  @Test
  void listIsPagedAndSortedByName() throws Exception {
    fill(alumnus, false, false, false);
    get(viewer, list("size=1&page=0"))
        .andExpect(jsonPath("$.total").value(2))
        .andExpect(jsonPath("$.items.length()").value(1))
        .andExpect(jsonPath("$.items[0].fullName").value("Айгерім Әбдіқызы"));
    get(viewer, list("size=1&page=1"))
        .andExpect(jsonPath("$.items[0].fullName").value("Тест Тестов"));
  }

  @Test
  void onlyApprovedAndNotBlockedPeopleAreListed() throws Exception {
    for (String status : List.of("pending", "rejected", "blocked")) {
      var other = member(school.gen2024(), status);
      get(viewer, "/alumni/" + other.id()).andExpect(status().isNotFound());
    }
    expectTotal("", 2);
    db.sql("insert into account_blocks (user_id, blocked_by) values (?, ?)")
        .params(alumnus.id(), user().id())
        .update();
    expectTotal("", 1);
    get(viewer, "/alumni/" + alumnus.id()).andExpect(status().isNotFound());
  }

  @Test
  void accessDependsOnStatusRoleAndSchool() throws Exception {
    String list = list("");
    String card = "/alumni/" + alumnus.id();
    get(null, list).andExpect(status().isUnauthorized());
    get(null, card).andExpect(status().isUnauthorized());

    for (var allowed :
        List.of(
            alumnus,
            ambassador(school.gen2023()),
            schoolAdmin(school),
            superAdmin(school.organizationId()))) {
      var session = login(allowed);
      get(session, list).andExpect(status().isOk());
      get(session, card).andExpect(status().isOk()).andExpect(jsonPath("$.mezunId").isNotEmpty());
    }
    for (String status : List.of("pending", "rejected")) {
      var session = login(member(school.gen2024(), status));
      get(session, list)
          .andExpect(status().isForbidden())
          .andExpect(jsonPath("$.code").value("not_approved"));
      get(session, card).andExpect(status().isNotFound());
      get(session, card + "/photo").andExpect(status().isNotFound());
    }
    var otherSchool = school(school.organizationId());
    for (var outsider :
        List.of(
            member(otherSchool.gen2024(), "approved"),
            member(otherSchool.gen2024(), "pending"),
            schoolAdmin(otherSchool),
            superAdmin(organization()))) {
      var session = login(outsider);
      get(session, list).andExpect(status().isNotFound());
      get(session, card).andExpect(status().isNotFound());
      get(session, card + "/photo").andExpect(status().isNotFound());
    }
  }

  @Test
  void profileIsValidatedAndNormalized() throws Exception {
    var session = login(member(school.gen2024(), "pending"));
    patch(null, "/me/profile", profile()).andExpect(status().isUnauthorized());
    var body = profile();
    body.put("city", "  ");
    body.put("skills", List.of(" Java ", "Java", "SQL"));
    patch(session, "/me/profile", body)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.city").isEmpty())
        .andExpect(jsonPath("$.skills.length()").value(2))
        .andExpect(jsonPath("$.skills[0]").value("Java"));
    for (var wrong :
        Map.of(
                "fullName",
                (Object) " ",
                "phone",
                "call me",
                "about",
                "x".repeat(1001),
                "industry",
                "nonsense",
                "skills",
                List.of(" "))
            .entrySet()) {
      var invalid = profile();
      invalid.put(wrong.getKey(), wrong.getValue());
      patch(session, "/me/profile", invalid).andExpect(status().isBadRequest());
    }
  }

  @Test
  void renamingAfterApprovalIsRecorded() throws Exception {
    fill(alumnus, false, false, false);
    fill(alumnus, false, false, false);
    assertThat(
            count(
                "select count(*) from audit_log where action = 'NAME_CHANGED' and target_id = ?",
                alumnus.id()))
        .isEqualTo(1);
  }

  private static Map<String, Object> profile() {
    var body = new HashMap<String, Object>();
    body.put("fullName", "Айгерім Әбдіқызы");
    body.put("city", "Шымкент");
    body.put("job", "Врач");
    body.put("industry", "medicine");
    body.put("about", null);
    body.put("skills", List.of("Хирургия", "\"Кавычки\", {скобки}"));
    body.put("phone", "+7 700 000 00 00");
    body.put("showPhone", false);
    body.put("showEmail", false);
    body.put("showCity", false);
    return body;
  }

  private void fill(TestUser user, boolean phone, boolean email, boolean city) throws Exception {
    var body = profile();
    body.put("showPhone", phone);
    body.put("showEmail", email);
    body.put("showCity", city);
    patch(login(user), "/me/profile", body)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.skills[1]").value("\"Кавычки\", {скобки}"));
  }

  private String list(String query) {
    return "/schools/" + school.id() + "/alumni?" + query;
  }

  private String body(Cookie session, String path) throws Exception {
    return get(session, path)
        .andExpect(status().isOk())
        .andReturn()
        .getResponse()
        .getContentAsString(StandardCharsets.UTF_8);
  }

  private void expectTotal(String query, int total) throws Exception {
    get(viewer, list(query))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.total").value(total))
        .andExpect(jsonPath("$.items.length()").value(total));
  }
}
