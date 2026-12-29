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

class EventTest extends FlowTest {

  private static final Map<String, Object> GO = Map.of("going", true);
  private static final Map<String, Object> LEAVE = Map.of("going", false);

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
    UUID generation = create(superAdmin, school.gen2024(), null);
    UUID wholeSchool = create(superAdmin, school.id(), null);
    UUID common = create(superAdmin, school.organizationId(), null);
    UUID alien =
        create(login(superAdmin(foreign.organizationId())), foreign.organizationId(), null);

    for (String status : List.of("pending", "approved")) {
      expectVisible(login(member(school.gen2024(), status)), generation, wholeSchool, common);
      var neighbour = login(member(school.gen2023(), status));
      expectVisible(neighbour, wholeSchool, common);
      get(neighbour, "/events/" + generation).andExpect(status().isNotFound());
      var outsider = login(member(otherSchool.gen2024(), status));
      expectVisible(outsider, common);
      get(outsider, "/events/" + wholeSchool).andExpect(status().isNotFound());
    }
    expectVisible(admin, generation, wholeSchool, common);
    expectVisible(superAdmin, generation, wholeSchool, common);
    get(superAdmin, "/events/" + alien).andExpect(status().isNotFound());

    get(null, "/events").andExpect(status().isUnauthorized());
    get(null, "/events/" + common).andExpect(status().isUnauthorized());
    var rejected = login(member(school.gen2024(), "rejected"));
    get(rejected, "/events").andExpect(status().isForbidden());
    get(rejected, "/events/" + common).andExpect(status().isForbidden());
  }

  @Test
  void filters() throws Exception {
    UUID generation = create(superAdmin, school.gen2024(), null);
    UUID wholeSchool = create(superAdmin, school.id(), null);
    var session = login(member(school.gen2024(), "approved"));
    expectList(session, "scope=generation", generation);
    expectList(session, "scope=organization");
    put(session, "/events/" + wholeSchool + "/rsvp", GO).andExpect(status().isOk());
    expectList(session, "mine=true", wholeSchool);
    expectList(session, "period=past");
    start(generation);
    expectList(session, "period=past", generation);
    expectList(session, "", wholeSchool);
    get(session, "/events?scope=nonsense").andExpect(status().isBadRequest());
  }

  @Test
  void lastPlaceGoesToOnePerson() throws Exception {
    for (int round = 0; round < 5; round++) {
      UUID id = create(admin, school.id(), 1);
      var first = login(member(school.gen2024(), "approved"));
      var second = login(member(school.gen2023(), "approved"));
      var statuses =
          together(
              List.of(
                  () -> put(first, rsvp(id), GO).andReturn().getResponse().getStatus(),
                  () -> put(second, rsvp(id), GO).andReturn().getResponse().getStatus()));
      assertThat(statuses).containsExactlyInAnyOrder(200, 409);
      assertThat(going(id)).isEqualTo(1);
    }
  }

  @Test
  void cancelledRsvpFreesThePlace() throws Exception {
    UUID id = create(admin, school.id(), 1);
    var first = login(member(school.gen2024(), "approved"));
    var second = login(member(school.gen2024(), "approved"));
    put(first, rsvp(id), LEAVE).andExpect(jsonPath("$.goingCount").value(0));
    // Повторное нажатие не занимает второе место.
    for (int i = 0; i < 2; i++) {
      put(first, rsvp(id), GO)
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.going").value(true))
          .andExpect(jsonPath("$.goingCount").value(1));
    }
    put(second, rsvp(id), GO)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("event_full"));
    put(first, rsvp(id), LEAVE).andExpect(jsonPath("$.going").value(false));
    put(second, rsvp(id), GO).andExpect(status().isOk());
    put(first, rsvp(id), GO).andExpect(status().isConflict());
  }

  @Test
  void onlyApprovedMembersOfTheScopeCanGo() throws Exception {
    UUID id = create(admin, school.gen2024(), null);
    put(null, rsvp(id), GO).andExpect(status().isUnauthorized());
    put(login(member(school.gen2024(), "pending")), rsvp(id), GO)
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("not_approved"));
    put(login(member(school.gen2024(), "rejected")), rsvp(id), GO)
        .andExpect(status().isForbidden());
    // Сотрудник без членства управляет ивентом, но сам не отмечается.
    put(admin, rsvp(id), GO).andExpect(status().isForbidden());
    put(login(member(school.gen2023(), "approved")), rsvp(id), GO).andExpect(status().isNotFound());
    put(login(member(foreign.gen2024(), "approved")), rsvp(id), GO)
        .andExpect(status().isNotFound());
    assertThat(going(id)).isZero();
    put(login(ambassador(school.gen2024())), rsvp(id), GO).andExpect(status().isOk());
  }

  @Test
  void blockedPersonLosesThePlace() throws Exception {
    UUID id = create(admin, school.id(), 1);
    var user = member(school.gen2024(), "approved");
    var session = login(user);
    put(session, rsvp(id), GO).andExpect(status().isOk());
    post(admin, "/admin/users/" + user.id() + "/block", null).andExpect(status().is2xxSuccessful());
    assertThat(going(id)).isZero();
    assertThat(put(session, rsvp(id), GO).andReturn().getResponse().getStatus()).isIn(401, 403);
  }

  @Test
  void eventsAreCreatedByRole() throws Exception {
    var ambassador = login(ambassador(school.gen2024()));
    get(ambassador, "/admin/scopes")
        .andExpect(jsonPath("$.length()").value(1))
        .andExpect(jsonPath("$[0].id").value(school.gen2024().toString()));
    get(admin, "/admin/scopes").andExpect(jsonPath("$.length()").value(3));
    get(superAdmin, "/admin/scopes").andExpect(jsonPath("$.length()").value(7));

    create(ambassador, school.gen2024(), null);
    create(admin, school.gen2023(), null);
    for (UUID scope :
        List.of(school.gen2023(), school.id(), school.organizationId(), otherSchool.gen2024())) {
      post(ambassador, "/admin/events", request(scope, null)).andExpect(status().isNotFound());
    }
    for (UUID scope : List.of(school.organizationId(), otherSchool.id(), otherSchool.gen2024())) {
      post(admin, "/admin/events", request(scope, null)).andExpect(status().isNotFound());
    }
    post(superAdmin, "/admin/events", request(foreign.id(), null)).andExpect(status().isNotFound());
    post(null, "/admin/events", request(school.id(), null)).andExpect(status().isUnauthorized());
    for (String status : List.of("pending", "approved", "rejected")) {
      var session = login(member(school.gen2024(), status));
      post(session, "/admin/events", request(school.gen2024(), null))
          .andExpect(status().isForbidden());
      get(session, "/admin/events").andExpect(status().isForbidden());
    }
  }

  @Test
  void foreignEventsCannotBeChanged() throws Exception {
    UUID id = create(admin, school.id(), null);
    for (var outsider :
        List.of(
            ambassador(school.gen2024()),
            schoolAdmin(otherSchool),
            superAdmin(foreign.organizationId()))) {
      var session = login(outsider);
      get(session, "/admin/events/" + id).andExpect(status().isNotFound());
      patch(session, "/admin/events/" + id, request(null, null)).andExpect(status().isNotFound());
      post(session, "/admin/events/" + id + "/cancel", null).andExpect(status().isNotFound());
    }
    var member = login(member(school.gen2024(), "approved"));
    patch(member, "/admin/events/" + id, request(null, null)).andExpect(status().isForbidden());
    post(member, "/admin/events/" + id + "/cancel", null).andExpect(status().isForbidden());
  }

  @Test
  void timeIsKazakhstanTime() throws Exception {
    UUID id = create(admin, school.id(), null);
    get(admin, "/admin/events/" + id)
        .andExpect(jsonPath("$.startsAt").value("2090-01-10T13:30:00Z"))
        .andExpect(jsonPath("$.startsAtLocal").value("2090-01-10T18:30:00"));
    var past = request(school.id(), null);
    past.put("startsAtLocal", "2020-01-10T18:30");
    post(admin, "/admin/events", past)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("event_in_past"));
  }

  @Test
  void capacityCannotDropBelowGoing() throws Exception {
    UUID id = create(admin, school.id(), null);
    for (int i = 0; i < 2; i++) {
      put(login(member(school.gen2024(), "approved")), rsvp(id), GO);
    }
    patch(admin, "/admin/events/" + id, request(null, 1))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("capacity_below_going"));
    patch(admin, "/admin/events/" + id, request(null, 2))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.capacity").value(2));
    post(admin, "/admin/events", request(school.id(), 0)).andExpect(status().isBadRequest());
  }

  @Test
  void cancelledAndStartedEventsAreClosed() throws Exception {
    var session = login(member(school.gen2024(), "approved"));
    UUID cancelled = create(admin, school.id(), null);
    post(admin, "/admin/events/" + cancelled + "/cancel", null)
        .andExpect(jsonPath("$.cancelled").value(true));
    get(session, "/events/" + cancelled).andExpect(jsonPath("$.cancelled").value(true));
    UUID started = create(admin, school.id(), null);
    start(started);
    for (var closed : Map.of(cancelled, "event_cancelled", started, "event_started").entrySet()) {
      put(session, rsvp(closed.getKey()), GO)
          .andExpect(status().isConflict())
          .andExpect(jsonPath("$.code").value(closed.getValue()));
      patch(admin, "/admin/events/" + closed.getKey(), request(null, null))
          .andExpect(status().isConflict());
    }
  }

  @Test
  void rsvpsAreExportedAndDeletedWithAccount() throws Exception {
    UUID id = create(admin, school.id(), 1);
    var user = member(school.gen2024(), "approved");
    var session = login(user);
    put(session, rsvp(id), GO);
    get(session, "/me/export")
        .andExpect(jsonPath("$.events.rsvps[0].title").value("Ивент"))
        .andExpect(jsonPath("$.events.rsvps[0].status").value("going"));
    delete(session, "/me", Map.of("password", PASSWORD)).andExpect(status().isNoContent());
    assertThat(going(id)).isZero();
  }

  private static String rsvp(UUID id) {
    return "/events/" + id + "/rsvp";
  }

  private long going(UUID id) {
    return count("select count(*) from event_rsvps where event_id = ? and status = 'going'", id);
  }

  private void start(UUID id) {
    db.sql("update events set starts_at = now() - interval '1 minute' where id = ?")
        .param(id)
        .update();
  }

  private void expectVisible(Cookie session, UUID... ids) throws Exception {
    expectList(session, "", ids);
    for (UUID id : ids) {
      get(session, "/events/" + id).andExpect(status().isOk());
    }
  }

  private void expectList(Cookie session, String query, UUID... ids) throws Exception {
    String body =
        get(session, "/events?" + query)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.total").value(ids.length))
            .andReturn()
            .getResponse()
            .getContentAsString();
    List<String> found = JsonPath.read(body, "$.items[*].id");
    assertThat(found)
        .containsExactlyInAnyOrderElementsOf(List.of(ids).stream().map(UUID::toString).toList());
  }

  private UUID create(Cookie session, UUID scope, Integer capacity) throws Exception {
    ResultActions result = post(session, "/admin/events", request(scope, capacity));
    result.andExpect(status().isOk());
    return UUID.fromString(
        JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id"));
  }

  private static Map<String, Object> request(UUID scope, Integer capacity) {
    var body = new HashMap<String, Object>();
    if (scope != null) {
      body.put("scopeId", scope);
    }
    body.put("title", "Ивент");
    body.put("description", "Описание");
    body.put("startsAtLocal", "2090-01-10T18:30");
    body.put("place", "Лицей");
    body.put("capacity", capacity);
    return body;
  }
}
