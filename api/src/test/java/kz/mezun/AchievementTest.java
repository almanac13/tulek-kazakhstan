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
import org.springframework.test.web.servlet.ResultActions;

class AchievementTest extends FlowTest {

  private TestSchool school;
  private TestSchool otherSchool;
  private TestUser author;
  private Cookie session;
  private Cookie admin;

  @BeforeEach
  void setUp() throws Exception {
    school = school(organization());
    otherSchool = school(school.organizationId());
    author = member(school.gen2024(), "approved");
    session = login(author);
    admin = login(schoolAdmin(school));
  }

  @Test
  void onlyOwnSchoolSeesAchievements() throws Exception {
    UUID id = add(session, "sport", 2024, null);
    expectList(session, "", id);
    expectList(login(member(school.gen2023(), "approved")), "", id);
    expectList(admin, "", id);
    expectList(login(superAdmin(school.organizationId())), "", id);
    get(null, list("")).andExpect(status().isUnauthorized());
    get(login(member(otherSchool.gen2024(), "approved")), list(""))
        .andExpect(status().isNotFound());
    get(login(schoolAdmin(otherSchool)), list("")).andExpect(status().isNotFound());
    get(login(superAdmin(organization())), list("")).andExpect(status().isNotFound());
    for (String status : List.of("pending", "rejected")) {
      get(login(member(school.gen2024(), status)), list("")).andExpect(status().isForbidden());
    }
    var blocked = blockedWithLiveSession();
    get(blocked, list("")).andExpect(status().is4xxClientError());
    post(blocked, "/achievements", body("sport", 2024, null))
        .andExpect(status().is4xxClientError());
  }

  @Test
  void onlyApprovedAdds() throws Exception {
    post(null, "/achievements", body("sport", 2024, null)).andExpect(status().isUnauthorized());
    post(admin, "/achievements", body("sport", 2024, null)).andExpect(status().isForbidden());
    for (String status : List.of("pending", "rejected")) {
      post(login(member(school.gen2024(), status)), "/achievements", body("sport", 2024, null))
          .andExpect(status().isForbidden())
          .andExpect(jsonPath("$.code").value("not_approved"));
    }
  }

  @Test
  void rejectsWrongValues() throws Exception {
    // Такая ссылка выполнилась бы в браузере читателя.
    for (String url :
        List.of(
            "javascript:alert(1)", "data:text/html,x", "//example.com", "https://a@b.example")) {
      post(session, "/achievements", body("sport", 2024, url))
          .andExpect(status().isBadRequest())
          .andExpect(jsonPath("$.code").value("url_invalid"));
    }
    post(session, "/achievements", body("sport", 2099, null))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("year_in_future"));
    post(session, "/achievements", body("nonsense", 2024, null)).andExpect(status().isBadRequest());
    expectList(session, "");
  }

  @Test
  void filters() throws Exception {
    UUID sport = add(session, "sport", 2023, null);
    UUID science = add(session, "science", 2024, "https://example.com/a?b=c");
    var other = login(member(school.gen2023(), "approved"));
    UUID foreign = add(other, "science", 2022, null);
    expectList(session, "", science, sport, foreign);
    expectList(session, "&category=science", science, foreign);
    expectList(session, "&year=2023", sport);
    expectList(session, "&mine=true", science, sport);
    get(session, list("&category=nonsense")).andExpect(status().isBadRequest());
  }

  @Test
  void onlyAuthorDeletes() throws Exception {
    UUID id = add(session, "sport", 2024, null);
    delete(null, "/achievements/" + id, null).andExpect(status().isUnauthorized());
    delete(login(member(school.gen2024(), "approved")), "/achievements/" + id, null)
        .andExpect(status().isNotFound());
    delete(admin, "/achievements/" + id, null).andExpect(status().isNotFound());
    delete(session, "/achievements/" + id, null).andExpect(status().isNoContent());
    expectList(session, "");
  }

  @Test
  void hiddenIsSeenOnlyByAuthorAndAdmin() throws Exception {
    UUID id = add(session, "sport", 2024, null);
    var classmate = login(member(school.gen2024(), "approved"));
    hide(admin, id, "hide").andExpect(status().isNoContent());
    expectList(classmate, "");
    get(session, list("")).andExpect(jsonPath("$.items[0].hidden").value(true));
    get(admin, list("")).andExpect(jsonPath("$.items[0].hidden").value(true));
    hide(admin, id, "restore").andExpect(status().isNoContent());
    expectList(classmate, "", id);
  }

  @Test
  void onlyAdminOfTheSchoolHides() throws Exception {
    UUID id = add(session, "sport", 2024, null);
    hide(null, id, "hide").andExpect(status().isUnauthorized());
    hide(session, id, "hide").andExpect(status().isForbidden());
    hide(login(ambassador(school.gen2024())), id, "hide").andExpect(status().isForbidden());
    hide(login(member(school.gen2024(), "pending")), id, "hide").andExpect(status().isForbidden());
    hide(blockedWithLiveSession(), id, "hide").andExpect(status().is4xxClientError());
    hide(login(schoolAdmin(otherSchool)), id, "hide").andExpect(status().isNotFound());
    hide(login(superAdmin(organization())), id, "hide").andExpect(status().isNotFound());
    hide(login(superAdmin(school.organizationId())), id, "hide").andExpect(status().isNoContent());
  }

  private Cookie blockedWithLiveSession() throws Exception {
    var user = member(school.gen2024(), "approved");
    var cookie = login(user);
    db.sql("update memberships set status = 'blocked' where user_id = ?").param(user.id()).update();
    return cookie;
  }

  private UUID add(Cookie cookie, String category, int year, String url) throws Exception {
    String response =
        post(cookie, "/achievements", body(category, year, url))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    return UUID.fromString(JsonPath.read(response, "$.id"));
  }

  private ResultActions hide(Cookie cookie, UUID id, String action) throws Exception {
    return post(cookie, "/admin/achievements/" + id + "/" + action, null);
  }

  private String list(String filters) {
    return "/achievements?school=" + school.id() + filters;
  }

  private void expectList(Cookie cookie, String filters, UUID... expected) throws Exception {
    String response =
        get(cookie, list(filters))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.total").value(expected.length))
            .andReturn()
            .getResponse()
            .getContentAsString();
    List<String> ids = JsonPath.read(response, "$.items[*].id");
    assertThat(ids)
        .containsExactly(List.of(expected).stream().map(UUID::toString).toArray(String[]::new));
  }

  private static Map<String, Object> body(String category, int year, String url) {
    var body = new HashMap<String, Object>();
    body.put("category", category);
    body.put("year", year);
    body.put("title", "Заголовок");
    body.put("url", url);
    return body;
  }
}
