package kz.mezun;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Collections;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

class AccessCodeTest extends FlowTest {

  private TestSchool school;

  @BeforeEach
  void setUp() {
    school = school(organization());
  }

  @Test
  void validCodeShowsSchoolAndYears() throws Exception {
    verify(codeFor(school))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.schoolName").value("Лицей " + school.prefix()))
        .andExpect(jsonPath("$.graduationYears[0]").value(2024))
        .andExpect(jsonPath("$.graduationYears[1]").value(2023));
  }

  @Test
  void codeIsAcceptedInAnySpelling() throws Exception {
    String code = codeFor(school);
    verify(" " + code.toLowerCase().replace("-", " ") + " ").andExpect(status().isOk());
  }

  @Test
  void wrongExpiredAndRevokedCodesAnswerTheSame() throws Exception {
    expectInvalid(verify("WRONG-CODE"));

    String expired = codeFor(school);
    db.sql("update access_codes set expires_at = now() - interval '1 second' where school_id = ?")
        .param(school.id())
        .update();
    expectInvalid(verify(expired));

    String revoked = codeFor(school);
    String current = codeFor(school);
    expectInvalid(verify(revoked));
    verify(current).andExpect(status().isOk());
  }

  @Test
  void sixthAttemptIsRejectedEvenWithValidCode() throws Exception {
    String valid = codeFor(school);
    for (int i = 0; i < 5; i++) {
      expectInvalid(verify("WRONG-" + i));
    }
    verify(valid)
        .andExpect(status().isTooManyRequests())
        .andExpect(header().exists("Retry-After"))
        .andExpect(jsonPath("$.code").value("too_many_requests"));

    address = "192.0.2." + (int) (Math.random() * 250);
    verify(valid).andExpect(status().isOk());
  }

  @Test
  void simultaneousGuessesDoNotBypassTheLimit() throws Exception {
    var statuses =
        together(
            Collections.nCopies(
                12, () -> verify("WRONG-CODE").andReturn().getResponse().getStatus()));
    assertThat(statuses).filteredOn(status -> status == 400).hasSize(5);
    assertThat(statuses).filteredOn(status -> status == 429).hasSize(7);
  }

  @Test
  void validCodesDoNotUseUpTheLimit() throws Exception {
    String valid = codeFor(school);
    for (int i = 0; i < 8; i++) {
      verify(valid).andExpect(status().isOk());
    }
  }

  @Test
  void attemptsOlderThanTheWindowDoNotCount() throws Exception {
    String valid = codeFor(school);
    for (int i = 0; i < 5; i++) {
      verify("WRONG-" + i);
    }
    db.sql("update rate_limit_attempts set occurred_at = occurred_at - interval '16 minutes'")
        .update();
    verify(valid).andExpect(status().isOk());
  }

  @Test
  void databaseKeepsNeitherCodeNorAddress() throws Exception {
    String code = codeFor(school);
    verify("WRONG-CODE");
    assertThat(
            db.sql("select encode(code_hash, 'escape') from access_codes where school_id = ?")
                .param(school.id())
                .query(String.class)
                .list())
        .noneMatch(hash -> hash.contains(code) || hash.contains(code.replace("-", "")));
    assertThat(
            db.sql("select encode(key_hash, 'escape') from rate_limit_attempts")
                .query(String.class)
                .list())
        .isNotEmpty()
        .noneMatch(hash -> hash.contains(address));
  }

  @Test
  void adminRotatesCodeAndOldOneStopsWorking() throws Exception {
    String old = codeFor(school);
    var admin = login(schoolAdmin(school));
    String response =
        post(admin, "/admin/schools/" + school.id() + "/access-codes", Map.of("lifetimeDays", 30))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    expectInvalid(verify(old));
    verify(json.readTree(response).get("code").asString()).andExpect(status().isOk());
    assertThat(
            db.sql(
                    "select count(*) from audit_log where action = 'ACCESS_CODE_ROTATED' and target_id = ?")
                .param(school.id())
                .query(Long.class)
                .single())
        .isEqualTo(1);
  }

  @Test
  void onlyAdminsOfTheSchoolRotateItsCode() throws Exception {
    String path = "/admin/schools/" + school.id() + "/access-codes";
    var body = Map.of("lifetimeDays", 30);
    post(null, path, body).andExpect(status().isUnauthorized());
    for (var outsider :
        new TestUser[] {
          member(school.gen2024(), "pending"),
          member(school.gen2024(), "approved"),
          ambassador(school.gen2024()),
          schoolAdmin(school(school.organizationId())),
          superAdmin(organization())
        }) {
      post(login(outsider), path, body).andExpect(status().isNotFound());
    }
    post(login(superAdmin(school.organizationId())), path, body).andExpect(status().isOk());
  }

  private ResultActions verify(String code) throws Exception {
    return post(null, "/access-codes/verify", Map.of("code", code));
  }

  private static void expectInvalid(ResultActions result) throws Exception {
    result
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("access_code_invalid"));
  }
}
