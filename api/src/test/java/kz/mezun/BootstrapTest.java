package kz.mezun;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.test.context.TestPropertySource;

/** Пустой сервер с настройками первого запуска. */
@TestPropertySource(
    properties = {
      "mezun.bootstrap.organization-name=Mezun",
      "mezun.bootstrap.organization-domain=Mezun.test",
      "mezun.bootstrap.super-admin-email=first@mezun.example"
    })
class BootstrapTest extends FlowTest {

  @Autowired
  @Qualifier("bootstrap")
  private ApplicationRunner bootstrap;

  @Test
  void firstSuperAdminIsInvitedOnce() throws Exception {
    String token = tokenIn(mailTo("first@mezun.example"));
    // Повторный запуск не отключает уже отправленную ссылку.
    bootstrap.run(new DefaultApplicationArguments());
    assertThat(count("select count(*) from organizations")).isEqualTo(1);
    assertThat(count("select count(*) from role_invitations")).isEqualTo(1);

    post(null, "/auth/accept-invitation", RolesTest.acceptance(token))
        .andExpect(status().isNoContent());
    get(login(new TestUser(null, "first@mezun.example")), "/me")
        .andExpect(jsonPath("$.roles[0].role").value("SUPER_ADMIN"));

    bootstrap.run(new DefaultApplicationArguments());
    assertThat(count("select count(*) from role_invitations")).isZero();
  }
}
