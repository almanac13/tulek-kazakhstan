package kz.mezun.auth;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.UUID;
import kz.mezun.membership.Access;
import kz.mezun.membership.AccessService;
import kz.mezun.membership.MembershipInfo;
import kz.mezun.membership.MembershipStatus;
import kz.mezun.membership.RoleGrant;
import kz.mezun.profile.Profiles;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class MeController {

  record MyMembership(
      MembershipStatus status,
      String schoolName,
      int graduationYear,
      @Schema(nullable = true) String className,
      @Schema(nullable = true) String mezunId,
      @Schema(nullable = true) String rejectionReason) {

    static MyMembership of(MembershipInfo info) {
      return new MyMembership(
          info.status(),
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

  MeController(AccessService access, UserRepository users, Profiles profiles) {
    this.access = access;
    this.users = users;
    this.profiles = profiles;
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
}
