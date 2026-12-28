package kz.mezun;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.Cookie;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

class RolesTest extends FlowTest {

  private TestSchool school;
  private TestUser superAdmin;
  private Cookie session;

  @BeforeEach
  void setUp() throws Exception {
    school = school(organization());
    superAdmin = superAdmin(school.organizationId());
    session = login(superAdmin);
  }

  @Test
  void superAdminGrantsAndRevokesRole() throws Exception {
    var target = member(school.gen2024(), "approved");
    var before = login(target);
    assign(session, target.email().toUpperCase(), "AMBASSADOR", school.gen2024())
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.invited").value(false));
    get(before, "/me").andExpect(status().isUnauthorized());

    var ambassador = login(target);
    get(ambassador, "/admin/memberships").andExpect(status().isOk());
    get(session, "/admin/roles")
        .andExpect(jsonPath("$.assignments.length()").value(2))
        .andExpect(jsonPath("$.assignments[1].email").value(target.email()))
        .andExpect(
            jsonPath("$.assignments[1].scopeName").value("Лицей " + school.prefix() + ", 2024"));

    revoke(session, target, "AMBASSADOR", school.gen2024()).andExpect(status().isNoContent());
    get(ambassador, "/me").andExpect(status().isUnauthorized());
    get(login(target), "/admin/memberships").andExpect(status().isForbidden());
    revoke(session, target, "AMBASSADOR", school.gen2024()).andExpect(status().isNotFound());
    assertThat(
            count(
                "select count(*) from audit_log where target_id = ? and action like 'ROLE_%'",
                target.id()))
        .isEqualTo(2);
  }

  @Test
  void onlySuperAdminManagesRoles() throws Exception {
    var target = member(school.gen2024(), "approved");
    assign(null, target.email(), "SCHOOL_ADMIN", school.id()).andExpect(status().isUnauthorized());
    for (var other :
        List.of(
            member(school.gen2024(), "pending"),
            member(school.gen2024(), "approved"),
            ambassador(school.gen2024()),
            schoolAdmin(school))) {
      var cookie = login(other);
      get(cookie, "/admin/roles").andExpect(status().isForbidden());
      assign(cookie, target.email(), "SCHOOL_ADMIN", school.id()).andExpect(status().isForbidden());
      assign(cookie, other.email(), "SUPER_ADMIN", school.organizationId())
          .andExpect(status().isForbidden());
      revoke(cookie, superAdmin, "SUPER_ADMIN", school.organizationId())
          .andExpect(status().isForbidden());
    }
  }

  @Test
  void otherOrganizationsDoNotExistForSuperAdmin() throws Exception {
    var foreign = school(organization());
    var foreignAdmin = schoolAdmin(foreign);
    var target = member(school.gen2024(), "approved");
    assign(session, target.email(), "SCHOOL_ADMIN", foreign.id()).andExpect(status().isNotFound());
    assign(session, target.email(), "SUPER_ADMIN", foreign.organizationId())
        .andExpect(status().isNotFound());
    assign(session, target.email(), "SCHOOL_ADMIN", UUID.randomUUID())
        .andExpect(status().isNotFound());
    revoke(session, foreignAdmin, "SCHOOL_ADMIN", foreign.id()).andExpect(status().isNotFound());
    get(session, "/admin/roles").andExpect(jsonPath("$.assignments.length()").value(1));
  }

  @Test
  void ownRolesCannotBeChanged() throws Exception {
    assign(session, superAdmin.email(), "SCHOOL_ADMIN", school.id())
        .andExpect(status().isForbidden());
    revoke(session, superAdmin, "SUPER_ADMIN", school.organizationId())
        .andExpect(status().isForbidden());
  }

  @Test
  void ambassadorMustBeApprovedInThatGeneration() throws Exception {
    for (var wrong :
        List.of(
            member(school.gen2024(), "pending"),
            member(school.gen2023(), "approved"),
            schoolAdmin(school))) {
      assign(session, wrong.email(), "AMBASSADOR", school.gen2024())
          .andExpect(status().isConflict())
          .andExpect(jsonPath("$.code").value("ambassador_not_member"));
    }
    assign(session, unique("nobody") + "@mezun.example", "AMBASSADOR", school.gen2024())
        .andExpect(status().isConflict());
    assign(session, member(school.gen2024(), "blocked").email(), "SCHOOL_ADMIN", school.id())
        .andExpect(status().isConflict());
  }

  @Test
  void personWithoutAccountIsInvited() throws Exception {
    String email = unique("staff") + "@mezun.example";
    assign(session, email, "SCHOOL_ADMIN", school.id())
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.invited").value(true));
    get(session, "/admin/roles").andExpect(jsonPath("$.invitations[0].email").value(email));
    var body = acceptance(tokenIn(mailTo(email)));
    post(null, "/auth/accept-invitation", body).andExpect(status().isNoContent());

    get(login(new TestUser(null, email)), "/me")
        .andExpect(jsonPath("$.memberships").isEmpty())
        .andExpect(jsonPath("$.roles[0].role").value("SCHOOL_ADMIN"));
    post(null, "/auth/accept-invitation", body).andExpect(status().isBadRequest());
  }

  @Test
  void cancelledReplacedAndOutdatedInvitationsDoNotWork() throws Exception {
    String email = unique("staff") + "@mezun.example";
    assign(session, email, "SCHOOL_ADMIN", school.id());
    String replaced = tokenIn(mailTo(email));
    assign(session, email, "SCHOOL_ADMIN", school.id());
    String cancelled = tokenIn(mailTo(email));
    expectInvalid(replaced);
    UUID invitation = id("select id from role_invitations where email = ?", email);
    delete(login(superAdmin(organization())), "/admin/role-invitations/" + invitation, null)
        .andExpect(status().isNotFound());
    delete(session, "/admin/role-invitations/" + invitation, null)
        .andExpect(status().isNoContent());
    expectInvalid(cancelled);

    // Пригласивший больше не SUPER_ADMIN.
    assign(session, email, "SUPER_ADMIN", school.organizationId());
    String token = tokenIn(mailTo(email));
    db.sql("delete from role_assignments where user_id = ?").param(superAdmin.id()).update();
    expectInvalid(token);
    assertThat(count("select count(*) from users where email = ?", email)).isZero();
  }

  @Test
  void invitationFromBlockedAdminDoesNotWork() throws Exception {
    String email = unique("staff") + "@mezun.example";
    assign(session, email, "SCHOOL_ADMIN", school.id());
    String token = tokenIn(mailTo(email));
    db.sql("insert into account_blocks (user_id, blocked_by) values (?, ?)")
        .params(superAdmin.id(), user().id())
        .update();
    expectInvalid(token);
  }

  private void expectInvalid(String token) throws Exception {
    post(null, "/auth/accept-invitation", acceptance(token))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("link_invalid"));
  }

  static Map<String, Object> acceptance(String token) {
    var body = new HashMap<String, Object>();
    body.put("token", token);
    body.put("fullName", "Сотрудник Лицея");
    body.put("password", PASSWORD);
    body.put("adult", true);
    body.put("consent", true);
    body.put("consentVersion", "draft-1");
    return body;
  }

  private ResultActions assign(Cookie cookie, String email, String role, UUID scope)
      throws Exception {
    return post(
        cookie,
        "/admin/roles",
        Map.of("email", email, "role", role, "scopeId", scope, "locale", "ru"));
  }

  private ResultActions revoke(Cookie cookie, TestUser user, String role, UUID scope)
      throws Exception {
    return delete(
        cookie,
        "/admin/roles?userId=%s&role=%s&scopeId=%s".formatted(user.id(), role, scope),
        null);
  }
}
