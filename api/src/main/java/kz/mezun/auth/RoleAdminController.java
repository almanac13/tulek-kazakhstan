package kz.mezun.auth;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import kz.mezun.common.ApiException;
import kz.mezun.common.CurrentUser;
import kz.mezun.membership.Role;
import kz.mezun.membership.Roles;
import kz.mezun.profile.Profiles;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Роли организации. Доступно только SUPER_ADMIN, права проверяет {@link Roles}. */
@RestController
@RequestMapping("/api/v1/admin")
class RoleAdminController {

  record AssignedRole(
      UUID userId, String fullName, String email, Role role, UUID scopeId, String scopeName) {}

  record PendingInvitation(UUID id, String email, Role role, String scopeName, Instant expiresAt) {}

  record RoleOverview(List<AssignedRole> assignments, List<PendingInvitation> invitations) {}

  record AssignRoleRequest(
      @NotBlank @Email @Size(max = 254) String email,
      @NotNull Role role,
      @NotNull UUID scopeId,
      @NotNull MailLocale locale) {

    @Override
    public String toString() {
      return "AssignRoleRequest";
    }
  }

  /** {@code invited}: аккаунта ещё нет, ушло письмо с приглашением. */
  record AssignRoleResult(boolean invited) {}

  private final Roles roles;
  private final Invitations invitations;
  private final UserRepository users;
  private final Profiles profiles;

  RoleAdminController(
      Roles roles, Invitations invitations, UserRepository users, Profiles profiles) {
    this.roles = roles;
    this.invitations = invitations;
    this.users = users;
    this.profiles = profiles;
  }

  @GetMapping("/roles")
  RoleOverview list() {
    List<Roles.Assignment> assignments = roles.list();
    List<UUID> ids = assignments.stream().map(Roles.Assignment::userId).distinct().toList();
    Map<UUID, String> names = profiles.namesOf(ids);
    Map<UUID, String> emails =
        users.findAllById(ids).stream().collect(Collectors.toMap(User::id, User::email));
    return new RoleOverview(
        assignments.stream()
            .map(a ->
                new AssignedRole(
                    a.userId(),
                    names.getOrDefault(a.userId(), ""),
                    emails.getOrDefault(a.userId(), ""),
                    a.grant().role(),
                    a.grant().scopeId(),
                    a.scopeName()))
            .toList(),
        invitations.active().stream()
            .filter(i -> roles.isManaged(i.grant()))
            .map(i ->
                new PendingInvitation(
                    i.id(), i.email(), i.grant().role(), roles.scopeName(i.grant()), i.expiresAt()))
            .toList());
  }

  @PostMapping("/roles")
  AssignRoleResult assign(@Valid @RequestBody AssignRoleRequest body) {
    var grant = roles.requireManaged(body.role(), body.scopeId());
    String email = body.email().strip();
    var user = users.findByEmail(email);
    if (user.isPresent()) {
      roles.grant(user.get().id(), body.role(), body.scopeId());
      return new AssignRoleResult(false);
    }
    if (body.role() == Role.AMBASSADOR) {
      throw ApiException.conflict("ambassador_not_member");
    }
    invitations.invite(email, grant, CurrentUser.id(), body.locale());
    return new AssignRoleResult(true);
  }

  @DeleteMapping("/roles")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void revoke(@RequestParam UUID userId, @RequestParam Role role, @RequestParam UUID scopeId) {
    roles.revoke(userId, role, scopeId);
  }

  @DeleteMapping("/role-invitations/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void cancelInvitation(@PathVariable UUID id) {
    invitations.cancel(id);
  }
}
