package kz.mezun;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.servlet.http.Cookie;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * Проверяет каждую ячейку docs/access-matrix.md. Для каждого запроса создаётся новый объект, чтобы
 * порядок строк ничего не менял.
 */
class AccessMatrixTest extends FlowTest {

  private static final Path DOCUMENT = Path.of("../docs/access-matrix.md");
  private static final String EMPTY = " []";
  private static final List<String> COLUMNS =
      List.of(
          "Гость",
          "pending",
          "approved",
          "rejected",
          "blocked",
          "AMB",
          "AMB 2023",
          "SCHOOL",
          "SUPER",
          "approved Б",
          "SCHOOL Б",
          "SUPER 2");

  private record Row(String route, String object, List<String> expected) {
    String key() {
      return object.isEmpty() ? route : route + " | " + object;
    }
  }

  /** {@code user} и {@code session} пусты у гостя. */
  private record Actor(String name, TestUser user, Cookie session) {}

  @FunctionalInterface
  private interface Call {
    ResultActions by(Actor actor) throws Exception;
  }

  @Autowired
  @Qualifier("requestMappingHandlerMapping")
  RequestMappingHandlerMapping mappings;

  private UUID organization;
  private TestSchool a;
  private TestSchool b;
  private TestSchool elsewhere;
  private final Map<String, Call> calls = new LinkedHashMap<>();

  @BeforeEach
  void setUp() {
    organization = organization();
    a = school(organization);
    b = school(organization);
    elsewhere = school(organization());
    // Последний SUPER_ADMIN не может удалить аккаунт, поэтому в каждой организации есть ещё один.
    superAdmin(organization);
    superAdmin(elsewhere.organizationId());
    accountCalls();
    memberCalls();
    adminCalls();
  }

  @Test
  void everyRouteHasARowAndEveryRowHasARoute() throws IOException {
    Set<String> routes =
        mappings.getHandlerMethods().keySet().stream()
            .flatMap(info ->
                info.getPatternValues().stream()
                    .filter(path -> path.startsWith("/api/v1/"))
                    .flatMap(path ->
                        info.getMethodsCondition().getMethods().stream()
                            .map(m -> m + " " + path.substring("/api/v1".length()))))
            .collect(Collectors.toCollection(TreeSet::new));
    Set<String> documented = rows().stream().map(Row::route).collect(Collectors.toSet());
    assertThat(documented).containsExactlyInAnyOrderElementsOf(routes);
    assertThat(rows().stream().map(Row::key).toList())
        .doesNotHaveDuplicates()
        .containsExactlyInAnyOrderElementsOf(calls.keySet());
  }

  @Test
  void everyCellMatchesTheApi() throws Exception {
    Map<String, Actor> actors = new HashMap<>();
    for (String name : COLUMNS) {
      actors.put(name, actor(name));
    }
    List<String> wrong = new ArrayList<>();
    for (Row row : rows()) {
      for (int i = 0; i < COLUMNS.size(); i++) {
        String name = COLUMNS.get(i);
        Actor actor = endsTheSession(row) ? actor(name) : actors.get(name);
        newAddress();
        String expected = row.expected().get(i);
        var response = calls.get(row.key()).by(actor).andReturn().getResponse();
        String got = String.valueOf(response.getStatus());
        if (expected.endsWith(EMPTY) && response.getContentAsString().equals("[]")) {
          got += EMPTY;
        }
        if (!got.equals(expected)) {
          wrong.add("%s, %s: expected %s, got %s".formatted(row.key(), name, expected, got));
        }
      }
    }
    assertThat(wrong).isEmpty();
  }

  private static boolean endsTheSession(Row row) {
    return Set.of("DELETE /me", "POST /auth/logout", "POST /me/application").contains(row.route());
  }

  private Actor actor(String name) throws Exception {
    TestUser user =
        switch (name) {
          case "Гость" -> null;
          case "pending", "approved", "rejected" -> member(a.gen2024(), name);
          case "blocked" -> member(a.gen2024(), "approved");
          case "AMB" -> ambassador(a.gen2024());
          case "AMB 2023" -> ambassador(a.gen2023());
          case "SCHOOL" -> schoolAdmin(a);
          case "SUPER" -> superAdmin(organization);
          case "approved Б" -> member(b.gen2024(), "approved");
          case "SCHOOL Б" -> schoolAdmin(b);
          case "SUPER 2" -> superAdmin(elsewhere.organizationId());
          default -> throw new IllegalArgumentException(name);
        };
    Cookie session = user == null ? null : login(user);
    if (name.equals("blocked")) {
      // Сессия остаётся: проверяется, что её одной мало.
      blockInDatabase(user);
    }
    return new Actor(name, user, session);
  }

  private void accountCalls() {
    calls.put("GET /auth/csrf", who -> get(who.session(), "/auth/csrf"));
    calls.put(
        "POST /access-codes/verify | верный код",
        who -> post(who.session(), "/access-codes/verify", Map.of("code", codeFor(a))));
    calls.put(
        "POST /auth/register | верный код",
        who ->
            post(
                who.session(),
                "/auth/register",
                Map.of(
                    "code",
                    codeFor(a),
                    "email",
                    unique("matrix") + "@mezun.example",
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
                    "ru")));
    calls.put(
        "POST /auth/verify-email | чужая ссылка",
        who -> post(who.session(), "/auth/verify-email", Map.of("token", "unknown")));
    calls.put(
        "POST /auth/accept-invitation | чужая ссылка",
        who ->
            post(
                who.session(),
                "/auth/accept-invitation",
                Map.of(
                    "token",
                    "unknown",
                    "fullName",
                    "Тест Тестов",
                    "password",
                    PASSWORD,
                    "adult",
                    true,
                    "consent",
                    true,
                    "consentVersion",
                    "draft-1")));
    calls.put(
        "POST /auth/login | свой пароль",
        who ->
            tryLogin(who.user() == null ? "nobody@mezun.example" : who.user().email(), PASSWORD));
    calls.put("POST /auth/logout", who -> post(who.session(), "/auth/logout", null));
    calls.put(
        "POST /auth/password/forgot",
        who ->
            post(
                who.session(),
                "/auth/password/forgot",
                Map.of("email", unique("matrix") + "@mezun.example", "locale", "ru")));
    calls.put(
        "POST /auth/password/reset | чужая ссылка",
        who ->
            post(
                who.session(),
                "/auth/password/reset",
                Map.of("token", "unknown", "password", PASSWORD)));

    calls.put("GET /me", who -> get(who.session(), "/me"));
    calls.put("GET /me/export", who -> get(who.session(), "/me/export"));
    calls.put("DELETE /me", who -> delete(who.session(), "/me", Map.of("password", PASSWORD)));
    calls.put("GET /me/profile", who -> get(who.session(), "/me/profile"));
    calls.put(
        "PATCH /me/profile",
        who ->
            patch(
                who.session(),
                "/me/profile",
                Map.of(
                    "fullName", "Тест Тестов",
                    "skills", List.of(),
                    "showPhone", false,
                    "showEmail", false,
                    "showCity", false)));
    calls.put("PUT /me/photo", who -> uploadPhoto(who.session(), "p.jpg", photo("phone.jpg")));
    calls.put(
        "GET /me/photo",
        who -> {
          uploadPhoto(who.session(), "p.jpg", photo("phone.jpg"));
          return get(who.session(), "/me/photo");
        });
    calls.put("DELETE /me/photo", who -> delete(who.session(), "/me/photo", null));
    calls.put(
        "POST /me/application | верный код",
        who ->
            post(
                who.session(),
                "/me/application",
                Map.of("code", codeFor(a), "graduationYear", 2024)));
  }

  private void memberCalls() {
    calls.put(
        "GET /schools/{id}/alumni | лицей А",
        who -> get(who.session(), "/schools/" + a.id() + "/alumni"));
    calls.put(
        "GET /alumni/{userId} | выпускник А",
        who -> get(who.session(), "/alumni/" + member(a.gen2024(), "approved").id()));
    calls.put(
        "GET /alumni/{userId}/photo | выпускник А",
        who -> {
          var person = member(a.gen2024(), "approved");
          uploadPhoto(login(person), "p.jpg", photo("phone.jpg"));
          return get(who.session(), "/alumni/" + person.id() + "/photo");
        });

    calls.put("GET /news | список", who -> get(who.session(), "/news"));
    calls.put(
        "GET /news/{id} | новость лицея А",
        who -> get(who.session(), "/news/" + news("school", a.id(), "published")));
    calls.put(
        "GET /news/{id} | черновик лицея А",
        who -> get(who.session(), "/news/" + news("school", a.id(), "draft")));
    calls.put(
        "GET /news/{id} | новость организации 1",
        who -> get(who.session(), "/news/" + news("organization", organization, "published")));
    calls.put("GET /events | список", who -> get(who.session(), "/events"));
    calls.put(
        "GET /events/{id} | ивент выпуска 2024",
        who -> get(who.session(), "/events/" + event("generation", a.gen2024())));
    calls.put(
        "GET /events/{id} | ивент лицея А",
        who -> get(who.session(), "/events/" + event("school", a.id())));
    calls.put(
        "GET /events/{id} | ивент организации 1",
        who -> get(who.session(), "/events/" + event("organization", organization)));
    calls.put(
        "PUT /events/{id}/rsvp | ивент выпуска 2024",
        who -> rsvp(who, event("generation", a.gen2024())));
    calls.put(
        "PUT /events/{id}/rsvp | ивент организации 1",
        who -> rsvp(who, event("organization", organization)));

    calls.put(
        "GET /achievements | лицей А", who -> get(who.session(), "/achievements?school=" + a.id()));
    calls.put(
        "POST /achievements | своё",
        who ->
            post(
                who.session(),
                "/achievements",
                Map.of("category", "sport", "year", 2024, "title", "Т")));
    calls.put(
        "DELETE /achievements/{id} | своё",
        who ->
            delete(
                who.session(),
                "/achievements/" + achievement(who.user() == null ? user().id() : who.user().id()),
                null));
    calls.put(
        "DELETE /achievements/{id} | чужое, лицей А",
        who -> delete(who.session(), "/achievements/" + someAchievement(), null));
    calls.put(
        "POST /reports | выпускник А",
        who -> report(who, "user", member(a.gen2024(), "approved").id()));
    calls.put(
        "POST /reports | достижение, лицей А",
        who -> report(who, "achievement", someAchievement()));

    calls.put("GET /campaigns | список", who -> get(who.session(), "/campaigns"));
    calls.put(
        "GET /campaigns/{id} | проект лицея А",
        who -> get(who.session(), "/campaigns/" + campaign("school", a.id())));
    calls.put(
        "GET /campaigns/{id} | проект организации 1",
        who -> get(who.session(), "/campaigns/" + campaign("organization", organization)));
    calls.put(
        "PUT /campaigns/{id}/interest | проект лицея А",
        who ->
            put(
                who.session(),
                "/campaigns/" + campaign("school", a.id()) + "/interest",
                Map.of("interested", true)));
  }

  private void adminCalls() {
    calls.put("GET /admin/scopes | список", who -> get(who.session(), "/admin/scopes"));
    calls.put("GET /admin/memberships | список", who -> get(who.session(), "/admin/memberships"));
    calls.put(
        "POST /admin/memberships/{id}/decision | заявка выпуска 2024",
        who ->
            post(
                who.session(),
                "/admin/memberships/" + membershipOf(member(a.gen2024(), "pending")) + "/decision",
                Map.of("decision", "approve")));
    calls.put(
        "POST /admin/users/{id}/block | approved лицея А",
        who -> block(who, member(a.gen2024(), "approved"), "block"));
    calls.put(
        "POST /admin/users/{id}/block | SCHOOL лицея А",
        who -> block(who, schoolAdmin(a), "block"));
    calls.put(
        "POST /admin/users/{id}/unblock | blocked лицея А",
        who -> {
          var person = member(a.gen2024(), "approved");
          blockInDatabase(person);
          return block(who, person, "unblock");
        });
    calls.put(
        "GET /admin/blocked-users | список", who -> get(who.session(), "/admin/blocked-users"));
    calls.put("GET /admin/schools | список", who -> get(who.session(), "/admin/schools"));
    calls.put(
        "POST /admin/schools/{id}/access-codes | лицей А",
        who ->
            post(
                who.session(),
                "/admin/schools/" + a.id() + "/access-codes",
                Map.of("lifetimeDays", 5)));

    calls.put("GET /admin/news | список", who -> get(who.session(), "/admin/news"));
    calls.put(
        "GET /admin/news/{id} | черновик лицея А",
        who -> get(who.session(), "/admin/news/" + news("school", a.id(), "draft")));
    Map<String, Object> news = Map.of("title", "Т", "body", "Т", "published", true);
    calls.put(
        "POST /admin/news | лицей А",
        who -> post(who.session(), "/admin/news", scoped(news, a.id())));
    calls.put(
        "POST /admin/news | организация 1",
        who -> post(who.session(), "/admin/news", scoped(news, organization)));
    calls.put(
        "PATCH /admin/news/{id} | новость лицея А",
        who -> patch(who.session(), "/admin/news/" + news("school", a.id(), "published"), news));
    calls.put(
        "PATCH /admin/news/{id} | новость организации 1",
        who ->
            patch(
                who.session(),
                "/admin/news/" + news("organization", organization, "published"),
                news));

    calls.put("GET /admin/events | список", who -> get(who.session(), "/admin/events"));
    calls.put(
        "GET /admin/events/{id} | ивент выпуска 2024",
        who -> get(who.session(), "/admin/events/" + event("generation", a.gen2024())));
    Map<String, Object> event =
        Map.of("title", "Т", "description", "Т", "place", "Т", "startsAtLocal", "2099-01-01T10:00");
    calls.put(
        "POST /admin/events | выпуск 2024",
        who -> post(who.session(), "/admin/events", scoped(event, a.gen2024())));
    calls.put(
        "POST /admin/events | лицей А",
        who -> post(who.session(), "/admin/events", scoped(event, a.id())));
    calls.put(
        "PATCH /admin/events/{id} | ивент выпуска 2024",
        who -> patch(who.session(), "/admin/events/" + event("generation", a.gen2024()), event));
    calls.put(
        "PATCH /admin/events/{id} | ивент лицея А",
        who -> patch(who.session(), "/admin/events/" + event("school", a.id()), event));
    calls.put(
        "POST /admin/events/{id}/cancel | ивент выпуска 2024",
        who ->
            post(
                who.session(),
                "/admin/events/" + event("generation", a.gen2024()) + "/cancel",
                null));

    calls.put("GET /admin/campaigns | список", who -> get(who.session(), "/admin/campaigns"));
    calls.put(
        "GET /admin/campaigns/{id} | проект лицея А",
        who -> get(who.session(), "/admin/campaigns/" + campaign("school", a.id())));
    calls.put(
        "GET /admin/campaigns/{id}/interests | проект лицея А",
        who -> get(who.session(), "/admin/campaigns/" + campaign("school", a.id()) + "/interests"));
    calls.put(
        "GET /admin/campaigns/{id}/interests | проект организации 1",
        who ->
            get(
                who.session(),
                "/admin/campaigns/" + campaign("organization", organization) + "/interests"));
    Map<String, Object> campaign =
        Map.of("title", "Т", "description", "Т", "goalKzt", 1, "raisedKzt", 0, "completed", false);
    calls.put(
        "POST /admin/campaigns | лицей А",
        who -> post(who.session(), "/admin/campaigns", scoped(campaign, a.id())));
    calls.put(
        "PATCH /admin/campaigns/{id} | проект лицея А",
        who -> patch(who.session(), "/admin/campaigns/" + campaign("school", a.id()), campaign));

    calls.put(
        "POST /admin/achievements/{id}/hide | лицей А",
        who -> post(who.session(), "/admin/achievements/" + someAchievement() + "/hide", null));
    calls.put(
        "POST /admin/achievements/{id}/restore | лицей А",
        who -> post(who.session(), "/admin/achievements/" + someAchievement() + "/restore", null));
    calls.put("GET /admin/reports | список", who -> get(who.session(), "/admin/reports"));
    calls.put(
        "POST /admin/reports/{id}/resolve | жалоба лицея А",
        who -> resolve(who, member(a.gen2024(), "approved")));
    calls.put(
        "POST /admin/reports/{id}/resolve | жалоба на SCHOOL лицея А",
        who -> {
          // Жалоба на того, кто спрашивает, если это админ лицея А.
          var person = who.name().equals("SCHOOL") ? who.user() : schoolAdmin(a);
          return resolve(who, person);
        });

    calls.put("GET /admin/roles | список", who -> get(who.session(), "/admin/roles"));
    calls.put(
        "POST /admin/roles | AMBASSADOR выпуска 2024",
        who -> assign(who, "AMBASSADOR", a.gen2024()));
    calls.put(
        "POST /admin/roles | SUPER_ADMIN организации 1",
        who -> assign(who, "SUPER_ADMIN", organization));
    calls.put(
        "DELETE /admin/roles | AMBASSADOR выпуска 2024",
        who ->
            delete(
                who.session(),
                "/admin/roles?userId=%s&role=AMBASSADOR&scopeId=%s"
                    .formatted(ambassador(a.gen2024()).id(), a.gen2024()),
                null));
    calls.put(
        "DELETE /admin/role-invitations/{id} | лицей А",
        who ->
            delete(
                who.session(),
                "/admin/role-invitations/"
                    + id(
                        """
                        insert into role_invitations
                            (email, role, scope_type, scope_id, invited_by, token_hash, expires_at)
                        values (?, 'SCHOOL_ADMIN', 'school', ?, uuidv7(),
                            sha256(uuidv7()::text::bytea), now() + interval '1 day')
                        returning id
                        """,
                        unique("invited") + "@mezun.example",
                        a.id()),
                null));
    calls.put("GET /admin/audit | список", who -> get(who.session(), "/admin/audit"));
  }

  private ResultActions rsvp(Actor who, UUID event) throws Exception {
    return put(who.session(), "/events/" + event + "/rsvp", Map.of("going", true));
  }

  private ResultActions report(Actor who, String type, UUID target) throws Exception {
    return post(
        who.session(),
        "/reports",
        Map.of("targetType", type, "targetId", target, "reason", "spam"));
  }

  private ResultActions block(Actor who, TestUser target, String action) throws Exception {
    return post(who.session(), "/admin/users/" + target.id() + "/" + action, null);
  }

  private ResultActions assign(Actor who, String role, UUID scope) throws Exception {
    return post(
        who.session(),
        "/admin/roles",
        Map.of(
            "email",
            member(a.gen2024(), "approved").email(),
            "role",
            role,
            "scopeId",
            scope,
            "locale",
            "ru"));
  }

  private ResultActions resolve(Actor who, TestUser target) throws Exception {
    UUID report =
        id(
            """
            insert into reports
                (school_id, reporter_id, target_type, target_id, target_user_id, reason)
            values (?, ?, 'user', ?, ?, 'spam') returning id
            """,
            a.id(),
            member(a.gen2024(), "approved").id(),
            target.id(),
            target.id());
    return post(who.session(), "/admin/reports/" + report + "/resolve", Map.of("accepted", false));
  }

  private void blockInDatabase(TestUser user) {
    db.sql("update memberships set status = 'blocked' where user_id = ?").param(user.id()).update();
    db.sql("insert into account_blocks (user_id, blocked_by) values (?, uuidv7())")
        .param(user.id())
        .update();
  }

  private UUID news(String scopeType, UUID scope, String status) {
    return id(
        """
        insert into news
            (organization_id, scope_type, scope_id, author_id, title, body, status, published_at)
        values (?, ?, ?, uuidv7(), 'Т', 'Т', ?, case when ? = 'published' then now() end)
        returning id
        """,
        organization,
        scopeType,
        scope,
        status,
        status);
  }

  private UUID event(String scopeType, UUID scope) {
    return id(
        """
        insert into events
            (organization_id, scope_type, scope_id, created_by, title, description, starts_at,
             place)
        values (?, ?, ?, uuidv7(), 'Т', 'Т', now() + interval '9 days', 'Т') returning id
        """,
        organization,
        scopeType,
        scope);
  }

  private UUID campaign(String scopeType, UUID scope) {
    return id(
        """
        insert into fund_campaigns
            (organization_id, scope_type, scope_id, created_by, title, description, goal_kzt)
        values (?, ?, ?, uuidv7(), 'Т', 'Т', 1) returning id
        """,
        organization,
        scopeType,
        scope);
  }

  private UUID achievement(UUID author) {
    return id(
        """
        insert into achievements (organization_id, user_id, category, year, title)
        values (?, ?, 'sport', 2024, 'Т') returning id
        """,
        organization,
        author);
  }

  private UUID someAchievement() {
    return achievement(member(a.gen2024(), "approved").id());
  }

  private static Map<String, Object> scoped(Map<String, Object> body, UUID scope) {
    var result = new HashMap<>(body);
    result.put("scopeId", scope);
    return result;
  }

  private static List<Row> rows() throws IOException {
    List<Row> rows = new ArrayList<>();
    for (String line : Files.readAllLines(DOCUMENT)) {
      if (line.startsWith("| Маршрут ")) {
        assertThat(cells(line).subList(2, cells(line).size())).isEqualTo(COLUMNS);
      }
      if (line.startsWith("| `")) {
        List<String> cells = cells(line);
        assertThat(cells).as(line).hasSize(COLUMNS.size() + 2);
        rows.add(
            new Row(
                cells.get(0).replace("`", ""),
                cells.get(1),
                cells.subList(2, cells.size()).stream().toList()));
      }
    }
    return rows;
  }

  private static List<String> cells(String line) {
    return Arrays.stream(line.substring(1, line.lastIndexOf('|')).split("\\|"))
        .map(String::strip)
        .toList();
  }
}
