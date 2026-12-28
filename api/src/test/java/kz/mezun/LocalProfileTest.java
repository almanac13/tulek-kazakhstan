package kz.mezun;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Import(PostgresTestConfiguration.class)
class LocalProfileTest {

  @Autowired private JdbcClient db;
  @Autowired private MockMvc mvc;

  @Test
  void seedHasThreeSchoolsWithThreeGenerationsEach() {
    assertThat(count("organizations")).isEqualTo(1);
    assertThat(
            db.sql("select count(*) from generations group by school_id").query(Long.class).list())
        .containsExactly(3L, 3L, 3L);
  }

  @Test
  void seedCoversEveryRoleAndStatus() {
    assertThat(
            db.sql("select distinct status from memberships order by 1").query(String.class).list())
        .containsExactly("approved", "blocked", "pending", "rejected");
    assertThat(db.sql("select role from role_assignments order by 1").query(String.class).list())
        .containsExactly("AMBASSADOR", "SCHOOL_ADMIN", "SCHOOL_ADMIN", "SUPER_ADMIN");
  }

  @Test
  void documentedPasswordMatchesSeed() {
    var encoder = Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8();
    assertThat(db.sql("select password_hash from users").query(String.class).list())
        .hasSize(8)
        .allMatch(hash -> encoder.matches("mezun-local-2026", hash));
  }

  @Test
  void documentedAccessCodesWork() throws Exception {
    for (String code : new String[] {"LOCAL-TLP", "LOCAL-SMR", "LOCAL-BRS"}) {
      mvc.perform(
              post("/api/v1/access-codes/verify")
                  .with(csrf())
                  .contentType(MediaType.APPLICATION_JSON)
                  .content("{\"code\": \"" + code + "\"}"))
          .andExpect(status().isOk());
    }
  }

  @Test
  void openApiIsAvailable() throws Exception {
    mvc.perform(get("/v3/api-docs"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.openapi").exists());
  }

  private long count(String table) {
    return db.sql("select count(*) from " + table).query(Long.class).single();
  }
}
