package kz.mezun;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.Cookie;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

class ApplicationReviewTest extends FlowTest {

  private static final Map<String, Object> APPROVE = Map.of("decision", "approve");
  private static final Map<String, Object> REJECT =
      Map.of("decision", "reject", "reason", "Нет в списке");

  private TestSchool school;
  private TestUser applicant;

  @BeforeEach
  void setUp() {
    school = school(organization());
    applicant = member(school.gen2024(), "pending");
  }

  @Test
  void everyReviewerOfTheScopeApproves() throws Exception {
    int number = 0;
    for (var reviewer :
        List.of(
            ambassador(school.gen2024()),
            schoolAdmin(school),
            superAdmin(school.organizationId()))) {
      var target = member(school.gen2024(), "pending");
      number++;
      decide(login(reviewer), target, APPROVE)
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.status").value("approved"))
          .andExpect(
              jsonPath("$.mezunId").value("%s-2024-%04d".formatted(school.prefix(), number)));
    }
    assertThat(auditCount("APPLICATION_APPROVED")).isEqualTo(3);
  }

  @Test
  void outsidersCannotSeeOrDecideApplication() throws Exception {
    decide(null, applicant, APPROVE).andExpect(status().isUnauthorized());
    var otherSchool = school(school.organizationId());
    var demoted = member(school.gen2024(), "rejected");
    grant(demoted, "AMBASSADOR", "generation", school.gen2024());
    for (var outsider :
        List.of(
            member(school.gen2024(), "pending"),
            member(school.gen2024(), "rejected"),
            member(school.gen2024(), "approved"),
            ambassador(school.gen2023()),
            ambassador(otherSchool.gen2024()),
            schoolAdmin(otherSchool),
            superAdmin(organization()),
            demoted)) {
      decide(login(outsider), applicant, APPROVE).andExpect(status().isNotFound());
    }
    assertThat(statusOf(applicant)).isEqualTo("pending");
  }

  @Test
  void nobodyDecidesOwnApplication() throws Exception {
    grant(applicant, "SCHOOL_ADMIN", "school", school.id());
    decide(login(applicant), applicant, APPROVE)
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("own_application"));
    assertThat(statusOf(applicant)).isEqualTo("pending");
  }

  @Test
  void queueShowsOnlyOwnScope() throws Exception {
    member(school.gen2023(), "pending");
    member(school.gen2024(), "approved");
    var otherSchool = school(school.organizationId());
    member(otherSchool.gen2024(), "pending");

    expectQueue(ambassador(school.gen2024()), 1);
    expectQueue(schoolAdmin(school), 2);
    expectQueue(superAdmin(school.organizationId()), 3);
    expectQueue(superAdmin(organization()), 0);

    get(null, "/admin/memberships").andExpect(status().isUnauthorized());
    get(login(member(school.gen2024(), "approved")), "/admin/memberships")
        .andExpect(status().isForbidden());
    get(login(applicant), "/admin/memberships").andExpect(status().isForbidden());
  }

  @Test
  void queueIsPaged() throws Exception {
    member(school.gen2024(), "pending");
    member(school.gen2024(), "pending");
    var admin = login(schoolAdmin(school));
    get(admin, "/admin/memberships?size=2&page=1")
        .andExpect(jsonPath("$.items.length()").value(1))
        .andExpect(jsonPath("$.total").value(3))
        .andExpect(jsonPath("$.items[0].fullName").value("Тест Тестов"));
    get(admin, "/admin/memberships?size=1000").andExpect(status().isBadRequest());
    get(admin, "/admin/memberships?status=nonsense").andExpect(status().isBadRequest());
  }

  @Test
  void rejectionNeedsReasonAndApplicantSeesItAndAppliesAgain() throws Exception {
    var admin = login(schoolAdmin(school));
    decide(admin, applicant, Map.of("decision", "reject"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("reason_required"));
    decide(admin, applicant, REJECT).andExpect(status().isOk());

    var session = login(applicant);
    get(session, "/me")
        .andExpect(jsonPath("$.memberships[0].status").value("rejected"))
        .andExpect(jsonPath("$.memberships[0].rejectionReason").value("Нет в списке"));

    var again = new HashMap<String, Object>();
    again.put("code", codeFor(school));
    again.put("graduationYear", 2023);
    again.put("className", null);
    var waiting = member(school.gen2024(), "pending");
    post(session, "/me/application", again).andExpect(status().isNoContent());
    // Повторная заявка встаёт в конец очереди.
    get(admin, "/admin/memberships")
        .andExpect(jsonPath("$.items[0].userId").value(waiting.id().toString()))
        .andExpect(jsonPath("$.items[1].userId").value(applicant.id().toString()));
    get(session, "/me")
        .andExpect(jsonPath("$.memberships[0].status").value("pending"))
        .andExpect(jsonPath("$.memberships[0].graduationYear").value(2023))
        .andExpect(jsonPath("$.memberships[0].rejectionReason").isEmpty());
    post(session, "/me/application", again)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("not_rejected"));
    decide(admin, applicant, APPROVE)
        .andExpect(jsonPath("$.mezunId").value(school.prefix() + "-2023-0001"));
  }

  @Test
  void simultaneousApprovalsGetDifferentNumbers() throws Exception {
    var admin = login(schoolAdmin(school));
    var applicants =
        IntStream.range(0, 8).mapToObj(i -> member(school.gen2024(), "pending")).toList();
    var statuses =
        together(
            applicants.stream()
                .<Callable<Integer>>map(target ->
                    () -> decide(admin, target, APPROVE).andReturn().getResponse().getStatus())
                .toList());
    assertThat(statuses).containsOnly(200);
    assertThat(
            db.sql(
                    """
                    select mezun_id from memberships
                    where generation_id = ? and mezun_id is not null order by mezun_id
                    """)
                .param(school.gen2024())
                .query(String.class)
                .list())
        .containsExactlyElementsOf(
            IntStream.rangeClosed(1, 8)
                .mapToObj(n -> "%s-2024-%04d".formatted(school.prefix(), n))
                .toList());
  }

  @Test
  void sameApplicationIsDecidedOnce() throws Exception {
    var admin = login(schoolAdmin(school));
    var ambassador = login(ambassador(school.gen2024()));
    var statuses =
        together(
            List.of(
                () -> decide(admin, applicant, APPROVE).andReturn().getResponse().getStatus(),
                () -> decide(ambassador, applicant, REJECT).andReturn().getResponse().getStatus()));
    assertThat(statuses).containsExactlyInAnyOrder(200, 409);
    assertThat(auditCount("APPLICATION_APPROVED") + auditCount("APPLICATION_REJECTED"))
        .isEqualTo(1);
  }

  @Test
  void blockingEndsAllSessionsAndPreventsLogin() throws Exception {
    var target = member(school.gen2024(), "approved");
    var phone = login(target);
    var laptop = login(target);
    get(phone, "/me").andExpect(status().isOk());

    block(login(schoolAdmin(school)), target).andExpect(status().isNoContent());

    get(phone, "/me").andExpect(status().isUnauthorized());
    get(laptop, "/me").andExpect(status().isUnauthorized());
    tryLogin(target.email(), PASSWORD)
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("account_blocked"));
    assertThat(statusOf(target)).isEqualTo("blocked");
    assertThat(auditCount("USER_BLOCKED")).isEqualTo(1);
  }

  /** Даже если сессия почему-то осталась, права читаются из базы. */
  @Test
  void blockedUserIsStoppedEvenWithLiveSession() throws Exception {
    var admin = schoolAdmin(school);
    var session = login(admin);
    db.sql("insert into account_blocks (user_id, blocked_by) values (?, ?)")
        .params(admin.id(), applicant.id())
        .update();
    get(session, "/me").andExpect(status().isForbidden());
    get(session, "/admin/memberships").andExpect(status().isForbidden());
    post(session, "/access-codes/verify", Map.of("code", "X")).andExpect(status().isForbidden());
  }

  @Test
  void superAdminBlocksAdminWithoutMembership() throws Exception {
    var admin = schoolAdmin(school);
    var session = login(admin);
    block(login(superAdmin(organization())), admin).andExpect(status().isNotFound());
    block(login(superAdmin(school.organizationId())), admin).andExpect(status().isNoContent());
    get(session, "/me").andExpect(status().isUnauthorized());
  }

  @Test
  void blockingRespectsScopeAndRank() throws Exception {
    var target = member(school.gen2024(), "approved");
    block(null, target).andExpect(status().isUnauthorized());
    block(login(ambassador(school.gen2024())), target).andExpect(status().isNotFound());
    block(login(schoolAdmin(school(school.organizationId()))), target)
        .andExpect(status().isNotFound());

    var equal = member(school.gen2024(), "approved");
    grant(equal, "SCHOOL_ADMIN", "school", school.id());
    block(login(schoolAdmin(school)), equal)
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("role_too_high"));
    block(login(equal), equal).andExpect(status().isForbidden());
    assertThat(statusOf(target)).isEqualTo("approved");
  }

  @Test
  void revokedRoleStopsWorkingAtOnce() throws Exception {
    var admin = schoolAdmin(school);
    var session = login(admin);
    get(session, "/admin/memberships").andExpect(status().isOk());
    db.sql("delete from role_assignments where user_id = ?").param(admin.id()).update();
    get(session, "/admin/memberships").andExpect(status().isForbidden());
    decide(session, applicant, APPROVE).andExpect(status().isNotFound());
  }

  private ResultActions decide(Cookie session, TestUser target, Map<String, Object> body)
      throws Exception {
    return post(session, "/admin/memberships/" + membershipOf(target) + "/decision", body);
  }

  private ResultActions block(Cookie session, TestUser target) throws Exception {
    return post(session, "/admin/users/" + target.id() + "/block", null);
  }

  private void expectQueue(TestUser reviewer, int total) throws Exception {
    get(login(reviewer), "/admin/memberships?status=pending")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.total").value(total))
        .andExpect(jsonPath("$.items.length()").value(total));
  }

  private long auditCount(String action) {
    return db.sql(
            """
            select count(*) from audit_log
            where action = ? and scope_id in (?, ?)
            """)
        .params(action, school.id(), school.gen2024())
        .query(Long.class)
        .single();
  }
}
