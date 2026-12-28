package kz.mezun.auth;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import kz.mezun.common.ClientAddress;
import kz.mezun.membership.Access;
import kz.mezun.membership.AccessService;
import kz.mezun.membership.MembershipInfo;
import kz.mezun.membership.MembershipStatus;
import kz.mezun.membership.RoleGrant;
import kz.mezun.profile.Profiles;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
class MeController {

  record MyMembership(
      MembershipStatus status,
      UUID schoolId,
      String schoolName,
      int graduationYear,
      @Schema(nullable = true) String className,
      @Schema(nullable = true) String mezunId,
      @Schema(nullable = true) String rejectionReason) {

    static MyMembership of(MembershipInfo info) {
      return new MyMembership(
          info.status(),
          info.generation().school().id(),
          info.generation().school().name(),
          info.generation().graduationYear(),
          info.className(),
          info.mezunId(),
          info.rejectionReason());
    }
  }

  /** У админа, который не выпускник, список memberships пуст. */
  record Me(
      UUID id,
      String email,
      String fullName,
      List<MyMembership> memberships,
      List<RoleGrant> roles) {}

  private final AccessService access;
  private final UserRepository users;
  private final Profiles profiles;
  private final Account account;
  private final Login login;

  MeController(
      AccessService access, UserRepository users, Profiles profiles, Account account, Login login) {
    this.access = access;
    this.users = users;
    this.profiles = profiles;
    this.account = account;
    this.login = login;
  }

  @GetMapping("/api/v1/me")
  Me me() {
    Access current = access.current();
    UUID id = current.userId();
    return new Me(
        id,
        users.findById(id).orElseThrow().email(),
        profiles.nameOf(id),
        current.membership().map(MyMembership::of).stream().toList(),
        current.roles());
  }

  @GetMapping("/api/v1/me/export")
  ResponseEntity<Map<String, Object>> export() {
    return ResponseEntity.ok()
        .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"mezun-my-data.json\"")
        .body(account.export(access.current().userId()));
  }

  record DeleteAccountRequest(@NotBlank @Size(max = 128) String password) {

    @Override
    public String toString() {
      return "DeleteAccountRequest";
    }
  }

  @DeleteMapping("/api/v1/me")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void delete(@Valid @RequestBody DeleteAccountRequest body, HttpServletRequest request) {
    UUID id = access.current().userId();
    login.confirm(id, body.password(), ClientAddress.of(request));
    account.delete(id);
  }
}
