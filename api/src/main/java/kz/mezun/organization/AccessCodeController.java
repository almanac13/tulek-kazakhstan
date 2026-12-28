package kz.mezun.organization;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import kz.mezun.common.ClientAddress;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/access-codes")
class AccessCodeController {

  record VerifyCodeRequest(@NotBlank @Size(max = 40) String code) {}

  record VerifiedCode(String schoolName, String city, List<Integer> graduationYears) {}

  private final AccessCodes codes;
  private final SchoolDirectory directory;

  AccessCodeController(AccessCodes codes, SchoolDirectory directory) {
    this.codes = codes;
    this.directory = directory;
  }

  @PostMapping("/verify")
  VerifiedCode verify(@Valid @RequestBody VerifyCodeRequest body, HttpServletRequest request) {
    SchoolInfo school = codes.verify(body.code(), ClientAddress.of(request));
    return new VerifiedCode(school.name(), school.city(), directory.graduationYears(school.id()));
  }
}
