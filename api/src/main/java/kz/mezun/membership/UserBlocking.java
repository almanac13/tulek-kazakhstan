package kz.mezun.membership;

import java.util.Optional;
import java.util.UUID;
import kz.mezun.audit.AuditLog;
import kz.mezun.common.ApiException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Блокировка аккаунта. Доступна SCHOOL_ADMIN для своего лицея и SUPER_ADMIN для организации. */
@Service
class UserBlocking {

  private record Scope(ScopeType type, UUID id) {}

  private final AccessService access;
  private final MembershipRepository memberships;
  private final JdbcClient db;
  private final AuditLog audit;
  private final ApplicationEventPublisher events;

  UserBlocking(
      AccessService access,
      MembershipRepository memberships,
      JdbcClient db,
      AuditLog audit,
      ApplicationEventPublisher events) {
    this.access = access;
    this.memberships = memberships;
    this.db = db;
    this.audit = audit;
    this.events = events;
  }

  @Transactional
  void block(UUID targetId) {
    Access actor = access.current();
    // Блокировка строки не даёт одновременному решению по заявке перезаписать статус.
    Optional<Membership> membership = memberships.lockByUser(targetId);
    Access target = access.of(targetId);
    Scope scope = commonScope(actor, target).orElseThrow(ApiException::notFound);
    if (targetId.equals(actor.userId())) {
      throw ApiException.forbidden("own_account");
    }
    Role actorRole = Access.highest(actor.roles()).orElseThrow();
    if (Access.highest(access.grants(targetId))
        .filter(r -> r.compareTo(actorRole) >= 0)
        .isPresent()) {
      throw ApiException.forbidden("role_too_high");
    }
    membership.ifPresent(Membership::block);
    int inserted =
        db.sql(
                """
                insert into account_blocks (user_id, blocked_by) values (?, ?)
                on conflict do nothing
                """)
            .params(targetId, actor.userId())
            .update();
    if (inserted > 0) {
      audit.record(
          actor.userId(),
          AuditLog.Action.USER_BLOCKED,
          "user",
          targetId,
          scope.type().name(),
          scope.id());
    }
    events.publishEvent(new UserBlocked(targetId));
  }

  /** Область, в которой actor управляет target: по членству или, для SUPER_ADMIN, по его роли. */
  private Optional<Scope> commonScope(Access actor, Access target) {
    var school = target.membership().map(m -> m.generation().school());
    if (school.filter(actor::canAdminister).isPresent()) {
      return Optional.of(new Scope(ScopeType.school, school.orElseThrow().id()));
    }
    return actor.scopes(Role.SUPER_ADMIN).stream()
        .filter(organization -> hasRoleWithin(target.userId(), organization))
        .findFirst()
        .map(organization -> new Scope(ScopeType.organization, organization));
  }

  private boolean hasRoleWithin(UUID userId, UUID organizationId) {
    return access.grants(userId).stream()
        .anyMatch(grant -> organizationId.equals(access.organizationOf(grant)));
  }
}
