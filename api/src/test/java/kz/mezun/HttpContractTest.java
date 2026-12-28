package kz.mezun;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

@SpringBootTest
@AutoConfigureMockMvc
@Import({PostgresTestConfiguration.class, HttpContractTest.ProbeController.class})
class HttpContractTest {

  private static final String USER_ID = "00000000-0000-7000-8000-000000000999";

  @Autowired private MockMvc mvc;
  @Autowired private ObjectProvider<UserDetailsService> userDetailsServices;

  /** Boot создаёт такого пользователя сам и пишет его пароль в лог. */
  @Test
  void thereIsNoDefaultUser() {
    assertThat(userDetailsServices.stream()).isEmpty();
  }

  @Test
  void healthIsPublicAndHidesDetails() throws Exception {
    mvc.perform(get("/actuator/health"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("UP"))
        .andExpect(jsonPath("$.components").doesNotExist());
  }

  @Test
  void otherActuatorEndpointsAreNotExposed() throws Exception {
    mvc.perform(get("/actuator/env").with(user(USER_ID))).andExpect(status().isNotFound());
  }

  @Test
  void guestGetsUnauthorizedProblem() throws Exception {
    mvc.perform(get("/api/v1/anything"))
        .andExpect(status().isUnauthorized())
        .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.status").value(401))
        .andExpect(jsonPath("$.instance").value("/api/v1/anything"));
  }

  @Test
  void unknownRouteIsNotFoundProblem() throws Exception {
    mvc.perform(get("/api/v1/anything").with(user(USER_ID)))
        .andExpect(status().isNotFound())
        .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
  }

  @Test
  void postWithoutCsrfTokenIsForbidden() throws Exception {
    mvc.perform(post("/test/echo").with(user(USER_ID)))
        .andExpect(status().isForbidden())
        .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
    mvc.perform(post("/test/echo").with(user(USER_ID)).with(csrf())).andExpect(status().isOk());
  }

  /** Как это делает браузер: токен из cookie возвращается в заголовке. */
  @Test
  void csrfTokenFromCookieIsAccepted() throws Exception {
    var cookie =
        mvc.perform(get("/api/v1/auth/csrf"))
            .andExpect(status().isNoContent())
            .andReturn()
            .getResponse()
            .getCookie("XSRF-TOKEN");
    mvc.perform(
            post("/api/v1/auth/logout").cookie(cookie).header("X-XSRF-TOKEN", cookie.getValue()))
        .andExpect(status().isNoContent());
    mvc.perform(post("/api/v1/auth/logout").cookie(cookie)).andExpect(status().isForbidden());
  }

  @Test
  void accessDeniedInControllerIsForbiddenProblem() throws Exception {
    mvc.perform(get("/test/denied").with(user(USER_ID)))
        .andExpect(status().isForbidden())
        .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
  }

  @Test
  void unexpectedErrorDoesNotLeakDetails() throws Exception {
    mvc.perform(get("/test/failure").with(user(USER_ID)))
        .andExpect(status().isInternalServerError())
        .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
        .andExpect(content().string(Matchers.not(Matchers.containsString("secret detail"))));
  }

  @Test
  void apiDocsAreOffOutsideLocalProfile() throws Exception {
    mvc.perform(get("/v3/api-docs")).andExpect(status().isNotFound());
    mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isNotFound());
  }

  @RestController
  static class ProbeController {

    @GetMapping("/test/failure")
    String failure() {
      throw new IllegalStateException("secret detail");
    }

    @GetMapping("/test/denied")
    String denied() {
      throw new AccessDeniedException("no");
    }

    @PostMapping("/test/echo")
    String echo() {
      return "ok";
    }
  }
}
