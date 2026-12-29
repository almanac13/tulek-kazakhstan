package kz.mezun;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.Cookie;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

class UnblockTest extends FlowTest {

  private TestSchool school;
  private Cookie admin;
  private Cookie superAdmin;

  @BeforeEach
  void setUp() throws Exception {
    school = school(organization());
    admin = login(schoolAdmin(school));
    superAdmin = login(superAdmin(school.organizationId()));
  }

  @Test
  void returnsThePreviousStatus() throws Exception {
    for (String status : List.of("approved", "pending", "rejected")) {
      var user = member(school.gen2024(), status);
      act(admin, user, "block").andExpect(status().isNoContent());
      tryLogin(user.email(), PASSWORD).andExpect(status().isForbidden());
      act(admin, user, "unblock").andExpect(status().isNoContent());
      assertThat(statusOf(user)).isEqualTo(status);
      login(user);
    }
  }

  @Test
  void respectsScopeAndRank() throws Exception {
    var user = member(school.gen2024(), "approved");
    act(admin, user, "unblock")
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("not_blocked"));
    act(superAdmin, user, "block").andExpect(status().isNoContent());
    act(null, user, "unblock").andExpect(status().isUnauthorized());
    act(login(member(school.gen2024(), "approved")), user, "unblock")
        .andExpect(status().isNotFound());
    act(login(member(school.gen2024(), "pending")), user, "unblock")
        .andExpect(status().isNotFound());
    act(login(ambassador(school.gen2024())), user, "unblock").andExpect(status().isNotFound());
    act(login(schoolAdmin(school(school.organizationId()))), user, "unblock")
        .andExpect(status().isNotFound());
    // Решение главного админа админ лицея не отменяет.
    act(admin, user, "unblock")
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("role_too_high"));
    act(superAdmin, user, "unblock").andExpect(status().isNoContent());
  }

  @Test
  void blockedListFollowsTheScope() throws Exception {
    var user = member(school.gen2024(), "approved");
    var staff = schoolAdmin(school);
    act(admin, user, "block").andExpect(status().isNoContent());
    act(superAdmin, staff, "block").andExpect(status().isNoContent());
    get(admin, "/admin/blocked-users")
        .andExpect(jsonPath("$.total").value(1))
        .andExpect(jsonPath("$.items[0].userId").value(user.id().toString()));
    get(superAdmin, "/admin/blocked-users").andExpect(jsonPath("$.total").value(2));
    get(login(schoolAdmin(school(school.organizationId()))), "/admin/blocked-users")
        .andExpect(jsonPath("$.total").value(0));
    get(null, "/admin/blocked-users").andExpect(status().isUnauthorized());
    get(login(ambassador(school.gen2024())), "/admin/blocked-users")
        .andExpect(status().isForbidden());
    act(superAdmin, staff, "unblock").andExpect(status().isNoContent());
    login(staff);
  }

  @Test
  void adminWhoBlockedSomeoneCanDeleteTheAccount() throws Exception {
    var leaving = schoolAdmin(school);
    var session = login(leaving);
    var user = member(school.gen2024(), "approved");
    act(session, user, "block").andExpect(status().isNoContent());
    delete(session, "/me", Map.of("password", PASSWORD)).andExpect(status().isNoContent());
    assertThat(statusOf(user)).isEqualTo("blocked");
    act(admin, user, "unblock").andExpect(status().isNoContent());
  }

  private ResultActions act(Cookie cookie, TestUser user, String action) throws Exception {
    return post(cookie, "/admin/users/" + user.id() + "/" + action, null);
  }
}
