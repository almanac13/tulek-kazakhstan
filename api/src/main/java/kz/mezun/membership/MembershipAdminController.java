package kz.mezun.membership;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import kz.mezun.common.ApiException;
import kz.mezun.common.PageResponse;
import kz.mezun.organization.AccessCodes;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin")
class MembershipAdminController {

  enum Decision {
    approve,
    reject
  }

  record DecisionRequest(
      @NotNull Decision decision, @Schema(nullable = true) @Size(max = 500) String reason) {}

  record NewCodeRequest(@NotNull @Min(1) @Max(365) Integer lifetimeDays) {}

  private final Applications applications;
  private final ManagedSchools schools;
  private final UserBlocking blocking;

  MembershipAdminController(
      Applications applications, ManagedSchools schools, UserBlocking blocking) {
    this.applications = applications;
    this.schools = schools;
    this.blocking = blocking;
  }

  @GetMapping("/memberships")
  PageResponse<Applications.ApplicationView> queue(
      @RequestParam(defaultValue = "pending") MembershipStatus status,
      @RequestParam(defaultValue = "0") @Min(0) @Max(10_000) int page,
      @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
    return applications.queue(status, page, size);
  }

  @PostMapping("/memberships/{id}/decision")
  Applications.ApplicationView decide(
      @PathVariable UUID id, @Valid @RequestBody DecisionRequest body) {
    boolean approve = body.decision() == Decision.approve;
    if (!approve && (body.reason() == null || body.reason().isBlank())) {
      throw ApiException.badRequest("reason_required");
    }
    return applications.decide(id, approve, approve ? null : body.reason().strip());
  }

  @PostMapping("/users/{id}/block")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void block(@PathVariable UUID id) {
    blocking.block(id);
  }

  @PostMapping("/users/{id}/unblock")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void unblock(@PathVariable UUID id) {
    blocking.unblock(id);
  }

  @GetMapping("/blocked-users")
  PageResponse<UserBlocking.BlockedUser> blocked(
      @RequestParam(defaultValue = "0") @Min(0) @Max(10_000) int page,
      @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
    return blocking.list(page, size);
  }

  @GetMapping("/schools")
  List<ManagedSchools.ManagedSchool> schools() {
    return schools.list();
  }

  @PostMapping("/schools/{id}/access-codes")
  AccessCodes.NewCode rotateCode(@PathVariable UUID id, @Valid @RequestBody NewCodeRequest body) {
    return schools.rotateCode(id, Duration.ofDays(body.lifetimeDays()));
  }
}
