package kz.mezun.moderation;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import kz.mezun.audit.AuditLog;
import kz.mezun.common.ApiException;
import kz.mezun.common.PageResponse;
import kz.mezun.membership.AccessService;
import kz.mezun.membership.Members;
import kz.mezun.membership.Role;
import kz.mezun.membership.RoleGrant;
import kz.mezun.membership.Scopes;
import kz.mezun.profile.Profiles;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Журнал действий организации. Только для SUPER_ADMIN и только чтение. */
@RestController
class JournalController {

  /** Имена читаются из профилей в момент запроса: после удаления аккаунта их нет. */
  record JournalEntry(
      UUID id,
      Instant createdAt,
      AuditLog.Action action,
      @Schema(nullable = true) String actorName,
      @Schema(nullable = true) String targetName,
      String scopeName) {}

  private final AuditLog audit;
  private final AccessService access;
  private final Scopes scopes;
  private final Members members;
  private final Profiles profiles;

  JournalController(
      AuditLog audit, AccessService access, Scopes scopes, Members members, Profiles profiles) {
    this.audit = audit;
    this.access = access;
    this.scopes = scopes;
    this.members = members;
    this.profiles = profiles;
  }

  @GetMapping("/api/v1/admin/audit")
  PageResponse<JournalEntry> list(
      @RequestParam(required = false) AuditLog.Action action,
      @RequestParam(defaultValue = "0") @Min(0) @Max(10_000) int page,
      @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
    Set<UUID> organizations =
        access.current().roles().stream()
            .filter(grant -> grant.role() == Role.SUPER_ADMIN)
            .map(RoleGrant::scopeId)
            .collect(Collectors.toSet());
    if (organizations.isEmpty()) {
      throw ApiException.forbidden("not_super_admin");
    }
    // Человек может быть ещё и админом лицея в другой организации, её журнал сюда не попадает.
    Map<UUID, String> scopeNames =
        scopes.managed().stream()
            .filter(scope -> organizations.contains(scope.organizationId()))
            .collect(Collectors.toMap(Scopes.Scope::id, Scopes.Scope::name));
    List<AuditLog.Entry> found = audit.find(scopeNames.keySet(), action, page, size);
    Map<UUID, UUID> applicants =
        members.usersOf(
            found.stream()
                .filter(e -> e.targetType().equals("membership"))
                .map(AuditLog.Entry::targetId)
                .toList());
    Map<UUID, String> names =
        profiles.namesOf(
            found.stream()
                .flatMap(e ->
                    Stream.of(e.actorId(), applicants.getOrDefault(e.targetId(), e.targetId())))
                .filter(Objects::nonNull)
                .distinct()
                .toList());
    return new PageResponse<>(
        found.stream()
            .map(e ->
                new JournalEntry(
                    e.id(),
                    e.createdAt(),
                    e.action(),
                    e.actorId() == null ? null : names.get(e.actorId()),
                    names.get(applicants.getOrDefault(e.targetId(), e.targetId())),
                    scopeNames.getOrDefault(e.scopeId(), "")))
            .toList(),
        page,
        size,
        audit.count(scopeNames.keySet(), action));
  }
}
