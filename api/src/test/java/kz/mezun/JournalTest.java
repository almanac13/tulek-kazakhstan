package kz.mezun;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpMethod;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

class JournalTest extends FlowTest {

  @Autowired
  @Qualifier("requestMappingHandlerMapping")
  RequestMappingHandlerMapping mappings;

  private final Set<String> checkedRoutes = new HashSet<>();
  private TestSchool school;
  private TestUser actor;
  private Cookie admin;

  @BeforeEach
  void setUp() throws Exception {
    school = school(organization());
    actor = superAdmin(school.organizationId());
    admin = login(actor);
  }

  /** Выполняет каждое изменяющее действие админки. Новый маршрут без проверки роняет тест. */
  @Test
  void everyModeratorActionIsRecorded() throws Exception {
    String decision = "/admin/memberships/{id}/decision";
    act("POST", decision, applicant(), Map.of("decision", "approve"), "APPLICATION_APPROVED");
    act(
        "POST",
        decision,
        applicant(),
        Map.of("decision", "reject", "reason", "Причина"),
        "APPLICATION_REJECTED");
    act(
        "POST",
        "/admin/schools/{id}/access-codes",
        school.id(),
        Map.of("lifetimeDays", 5),
        "ACCESS_CODE_ROTATED");

    var person = member(school.gen2024(), "approved");
    act("POST", "/admin/users/{id}/block", person.id(), null, "USER_BLOCKED");
    act("POST", "/admin/users/{id}/unblock", person.id(), null, "USER_UNBLOCKED");

    act("POST", "/admin/roles", null, role(person.email()), "ROLE_GRANTED");
    act("POST", "/admin/roles", null, role(unique("new") + "@mezun.example"), "INVITATION_SENT");
    UUID invitation = id("select id from role_invitations where scope_id = ? limit 1", school.id());
    act("DELETE", "/admin/role-invitations/{id}", invitation, null, "INVITATION_CANCELLED");
    String revoke = "?userId=%s&role=SCHOOL_ADMIN&scopeId=%s".formatted(person.id(), school.id());
    act("DELETE", "/admin/roles", revoke, null, null, "ROLE_REVOKED");

    Map<String, Object> news = Map.of("title", "Т", "body", "Т", "published", true);
    UUID newsId = act("POST", "/admin/news", null, scoped(news), "NEWS_CREATED");
    act("PATCH", "/admin/news/{id}", newsId, news, "NEWS_UPDATED");

    Map<String, Object> event =
        Map.of("title", "Т", "description", "Т", "place", "Т", "startsAtLocal", "2099-01-01T10:00");
    UUID eventId = act("POST", "/admin/events", null, scoped(event), "EVENT_CREATED");
    act("PATCH", "/admin/events/{id}", eventId, event, "EVENT_UPDATED");
    act("POST", "/admin/events/{id}/cancel", eventId, null, "EVENT_CANCELLED");

    Map<String, Object> campaign =
        Map.of("title", "Т", "description", "Т", "goalKzt", 1, "raisedKzt", 0, "completed", false);
    UUID campaignId = act("POST", "/admin/campaigns", null, scoped(campaign), "CAMPAIGN_CREATED");
    act("PATCH", "/admin/campaigns/{id}", campaignId, campaign, "CAMPAIGN_UPDATED");

    UUID achievement =
        id(
            """
            insert into achievements (organization_id, user_id, category, year, title)
            values (?, ?, 'sport', 2024, 'Т') returning id
            """,
            school.organizationId(),
            person.id());
    act("POST", "/admin/achievements/{id}/hide", achievement, null, "ACHIEVEMENT_HIDDEN");
    act("POST", "/admin/achievements/{id}/restore", achievement, null, "ACHIEVEMENT_RESTORED");

    String resolve = "/admin/reports/{id}/resolve";
    act("POST", resolve, report(person), Map.of("accepted", true), "REPORT_ACCEPTED");
    act("POST", resolve, report(person), Map.of("accepted", false), "REPORT_DISMISSED");

    assertThat(checkedRoutes).containsAll(changingAdminRoutes());
  }

  @Test
  void journalIsForSuperAdminOfTheOrganization() throws Exception {
    var schoolAdmin = schoolAdmin(school);
    var person = member(school.gen2024(), "pending");
    post(
            login(schoolAdmin),
            "/admin/memberships/" + membershipOf(person) + "/decision",
            Map.of("decision", "approve"))
        .andExpect(status().isOk());
    String response =
        get(admin, "/admin/audit")
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.total").value(1))
            .andExpect(jsonPath("$.items[0].action").value("APPLICATION_APPROVED"))
            .andExpect(jsonPath("$.items[0].actorName").value("Тест Тестов"))
            .andExpect(jsonPath("$.items[0].targetName").value("Тест Тестов"))
            .andExpect(jsonPath("$.items[0].scopeName").isNotEmpty())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(response).doesNotContain(person.email());
    get(admin, "/admin/audit?action=USER_BLOCKED").andExpect(jsonPath("$.total").value(0));
    get(admin, "/admin/audit?action=nonsense").andExpect(status().isBadRequest());

    get(login(superAdmin(organization())), "/admin/audit").andExpect(jsonPath("$.total").value(0));
    get(null, "/admin/audit").andExpect(status().isUnauthorized());
    for (var closed :
        List.of(
            schoolAdmin,
            ambassador(school.gen2024()),
            member(school.gen2024(), "approved"),
            member(school.gen2024(), "pending"))) {
      get(login(closed), "/admin/audit").andExpect(status().isForbidden());
    }
  }

  /** Админ лицея чужой организации видит только журнал той, где он SUPER_ADMIN. */
  @Test
  void secondRoleDoesNotWidenTheJournal() throws Exception {
    var foreign = school(organization());
    grant(actor, "SCHOOL_ADMIN", "school", foreign.id());
    db.sql(
            """
            insert into audit_log (actor_id, action, target_type, target_id, scope_type, scope_id)
            values (?, 'ACCESS_CODE_ROTATED', 'school', ?, 'school', ?)
            """)
        .params(actor.id(), foreign.id(), foreign.id())
        .update();
    get(login(actor), "/admin/audit").andExpect(jsonPath("$.total").value(0));
  }

  private UUID act(String method, String route, UUID target, Object body, String action)
      throws Exception {
    return act(method, route, "", target, body, action);
  }

  private UUID act(
      String method, String route, String query, UUID target, Object body, String action)
      throws Exception {
    long before = recorded(action);
    String path = route.replace("{id}", String.valueOf(target)) + query;
    var response =
        switch (HttpMethod.valueOf(method).name()) {
          case "POST" -> post(admin, path, body);
          case "PATCH" -> patch(admin, path, body);
          default -> delete(admin, path, body);
        };
    String content =
        response
            .andExpect(status().is2xxSuccessful())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(recorded(action)).as(action).isEqualTo(before + 1);
    checkedRoutes.add(method + " /api/v1" + route);
    return content.contains("\"id\"") ? UUID.fromString(JsonPath.read(content, "$.id")) : null;
  }

  private long recorded(String action) {
    return count(
        "select count(*) from audit_log where actor_id = ? and action = ?", actor.id(), action);
  }

  private Set<String> changingAdminRoutes() {
    return mappings.getHandlerMethods().keySet().stream()
        .filter(info -> !info.getMethodsCondition().getMethods().contains(RequestMethod.GET))
        .flatMap(info ->
            info.getPatternValues().stream()
                .filter(path -> path.startsWith("/api/v1/admin/"))
                .flatMap(path ->
                    info.getMethodsCondition().getMethods().stream().map(m -> m + " " + path)))
        .collect(Collectors.toSet());
  }

  private UUID applicant() {
    return membershipOf(member(school.gen2024(), "pending"));
  }

  private UUID report(TestUser target) {
    return id(
        """
        insert into reports
            (school_id, reporter_id, target_type, target_id, target_user_id, reason)
        values (?, ?, 'user', ?, ?, 'spam') returning id
        """,
        school.id(),
        member(school.gen2024(), "approved").id(),
        target.id(),
        target.id());
  }

  private Map<String, Object> role(String email) {
    return Map.of("email", email, "role", "SCHOOL_ADMIN", "scopeId", school.id(), "locale", "ru");
  }

  private Map<String, Object> scoped(Map<String, Object> body) {
    var result = new HashMap<>(body);
    result.put("scopeId", school.id());
    return result;
  }
}
