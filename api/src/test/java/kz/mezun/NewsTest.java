package kz.mezun;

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

class NewsTest extends FlowTest {

  private TestSchool school;
  private TestSchool otherSchool;
  private TestSchool foreign;
  private Cookie superAdmin;
  private Cookie admin;

  @BeforeEach
  void setUp() throws Exception {
    school = school(organization());
    otherSchool = school(school.organizationId());
    foreign = school(organization());
    superAdmin = login(superAdmin(school.organizationId()));
    admin = login(schoolAdmin(school));
  }

  @Test
  void everyScopeIsVisibleToItsPeopleOnly() throws Exception {
    UUID own = publish(superAdmin, school.id());
    UUID other = publish(superAdmin, otherSchool.id());
    UUID common = publish(superAdmin, school.organizationId());
    UUID alien = publish(login(superAdmin(foreign.organizationId())), foreign.organizationId());

    for (var reader :
        List.of(
            member(school.gen2024(), "pending"),
            member(school.gen2024(), "approved"),
            ambassador(school.gen2023()),
            schoolAdmin(school))) {
      var session = login(reader);
      get(session, "/news")
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.total").value(2))
          .andExpect(jsonPath("$.items[0].id").value(common.toString()))
          .andExpect(jsonPath("$.items[1].id").value(own.toString()));
      get(session, "/news/" + own).andExpect(status().isOk());
      get(session, "/news/" + common).andExpect(status().isOk());
      get(session, "/news/" + other).andExpect(status().isNotFound());
      get(session, "/news/" + alien).andExpect(status().isNotFound());
    }
    get(superAdmin, "/news").andExpect(jsonPath("$.total").value(3));
    get(superAdmin, "/news/" + alien).andExpect(status().isNotFound());
  }

  @Test
  void guestsRejectedAndBlockedReadNothing() throws Exception {
    UUID id = publish(admin, school.id());
    for (String path : List.of("/news", "/news/" + id)) {
      get(null, path).andExpect(status().isUnauthorized());
      get(login(member(school.gen2024(), "rejected")), path).andExpect(status().isForbidden());
      var user = member(school.gen2024(), "approved");
      var session = login(user);
      db.sql("update memberships set status = 'blocked' where user_id = ?")
          .param(user.id())
          .update();
      get(session, path).andExpect(status().isForbidden());
    }
  }

  @Test
  void draftIsVisibleOnlyInAdmin() throws Exception {
    UUID id = create(admin, school.id(), false);
    // Черновик не видят в общем списке даже админы.
    for (var session :
        List.of(
            login(member(school.gen2024(), "approved")),
            login(ambassador(school.gen2024())),
            admin,
            superAdmin)) {
      get(session, "/news").andExpect(jsonPath("$.total").value(0));
      get(session, "/news/" + id).andExpect(status().isNotFound());
    }
    get(admin, "/admin/news/" + id)
        .andExpect(jsonPath("$.status").value("draft"))
        .andExpect(jsonPath("$.publishedAt").isEmpty());

    String published =
        JsonPath.read(
            patch(admin, "/admin/news/" + id, text(true))
                .andReturn()
                .getResponse()
                .getContentAsString(),
            "$.publishedAt");
    var reader = login(member(school.gen2024(), "pending"));
    get(reader, "/news/" + id).andExpect(status().isOk());
    patch(admin, "/admin/news/" + id, text(true))
        .andExpect(jsonPath("$.publishedAt").value(published));

    patch(admin, "/admin/news/" + id, text(false)).andExpect(status().isOk());
    get(reader, "/news/" + id).andExpect(status().isNotFound());
  }

  @Test
  void onlyAdminsOfTheScopeWriteNews() throws Exception {
    UUID id = create(admin, school.id(), false);
    post(null, "/admin/news", request(school.id(), true)).andExpect(status().isUnauthorized());
    for (var user :
        List.of(
            member(school.gen2024(), "pending"),
            member(school.gen2024(), "approved"),
            member(school.gen2024(), "rejected"),
            ambassador(school.gen2024()))) {
      var session = login(user);
      get(session, "/admin/news").andExpect(status().isForbidden());
      get(session, "/admin/news/" + id).andExpect(status().isForbidden());
      post(session, "/admin/news", request(school.id(), true)).andExpect(status().isForbidden());
      patch(session, "/admin/news/" + id, text(true)).andExpect(status().isForbidden());
    }
    for (UUID scope :
        List.of(
            school.organizationId(),
            otherSchool.id(),
            foreign.id(),
            school.gen2024(),
            UUID.randomUUID())) {
      post(admin, "/admin/news", request(scope, true)).andExpect(status().isNotFound());
    }
    for (var outsider : List.of(schoolAdmin(otherSchool), superAdmin(foreign.organizationId()))) {
      var session = login(outsider);
      get(session, "/admin/news").andExpect(jsonPath("$.total").value(0));
      get(session, "/admin/news/" + id).andExpect(status().isNotFound());
      patch(session, "/admin/news/" + id, text(true)).andExpect(status().isNotFound());
    }
    patch(superAdmin, "/admin/news/" + id, text(true)).andExpect(status().isOk());
  }

  @Test
  void newsIsPagedAndValidated() throws Exception {
    for (int i = 0; i < 3; i++) {
      publish(admin, school.id());
    }
    get(admin, "/news?size=2&page=1")
        .andExpect(jsonPath("$.total").value(3))
        .andExpect(jsonPath("$.items.length()").value(1));
    var empty = new HashMap<>(request(school.id(), true));
    empty.put("title", "  ");
    post(admin, "/admin/news", empty).andExpect(status().isBadRequest());
  }

  private UUID publish(Cookie session, UUID scope) throws Exception {
    return create(session, scope, true);
  }

  private UUID create(Cookie session, UUID scope, boolean published) throws Exception {
    ResultActions result = post(session, "/admin/news", request(scope, published));
    result.andExpect(status().isOk());
    return UUID.fromString(
        JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id"));
  }

  private static Map<String, Object> request(UUID scope, boolean published) {
    return Map.of("scopeId", scope, "title", "Новость", "body", "Текст", "published", published);
  }

  private static Map<String, Object> text(boolean published) {
    return Map.of("title", "Новое имя", "body", "Новый текст", "published", published);
  }
}
