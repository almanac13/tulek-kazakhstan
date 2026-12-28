package kz.mezun.membership;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import kz.mezun.common.ClientAddress;
import kz.mezun.organization.AccessCodes;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
class ApplicationController {

  record ResubmitRequest(
      @NotBlank @Size(max = 40) String code,
      @NotNull Integer graduationYear,
      @Schema(nullable = true) @Size(max = 20) String className) {}

  private final AccessCodes codes;
  private final Applications applications;

  ApplicationController(AccessCodes codes, Applications applications) {
    this.codes = codes;
    this.applications = applications;
  }

  /** Повторная заявка. Код проверяется с тем же лимитом, что и при регистрации. */
  @PostMapping("/api/v1/me/application")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void resubmit(@Valid @RequestBody ResubmitRequest body, HttpServletRequest request) {
    var school = codes.verify(body.code(), ClientAddress.of(request));
    applications.resubmit(school, body.graduationYear(), body.className());
  }
}
