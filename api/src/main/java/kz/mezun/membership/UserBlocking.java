package kz.mezun.membership;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import kz.mezun.audit.AuditLog;
import kz.mezun.common.ApiException;
import kz.mezun.common.IdList;
import kz.mezun.common.PageResponse;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Блокировка аккаунта. Доступна SCHOOL_ADMIN для своего лицея и SUPER_ADMIN для организации. */
@Service
class UserBlocking {

  private record Scope(ScopeType type, UUID id) {}

  record BlockedUser(
      UUID userId,
      String fullName,
      @Schema(nullable = true) String generationName,
      @Schema(nullable = true) Instant blockedAt) {}

  private final AccessService access;
  private final MembershipRepository memberships;
  private final JdbcClient db;
  private final AuditLog audit;
  private final ApplicationEventPublisher events;
  private final Scopes scopes;
  private final ApplicantNames names;

  UserBlocking(
      AccessService access,
      MembershipRepository memberships,
      JdbcClient db,
      AuditLog audit,
      ApplicationEventPublisher events,
      Scopes scopes,
      ApplicantNames names) {
    this.access = access;
    this.memberships = memberships;
    this.db = db;
    this.audit = audit;
    this.events = events;
    this.scopes = scopes;
    this.names = names;
  }

  @Transactional
  void block(UUID targetId) {
    Access actor = access.current();
    // Блокировка строки не даёт одновременному решению по заявке перезаписать статус.
    Optional<Membership> membership = memberships.lockByUser(targetId);
    Access target = access.of(targetId);
    Scope scope = requireAuthority(actor, target);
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

  /** SCHOOL_ADMIN не снимает блокировку, которую поставил SUPER_ADMIN. */
  @Transactional
  void unblock(UUID targetId) {
    Access actor = access.current();
    Optional<Membership> membership = memberships.lockByUser(targetId);
    Access target = access.of(targetId);
    Scope scope = requireAuthority(actor, target);
    if (!target.isBlocked()) {
      throw ApiException.conflict("not_blocked");
    }
    db.sql("select blocked_by from account_blocks where user_id = ?")
        .param(targetId)
        .query(UUID.class)
        .optional()
        .flatMap(blocker -> Access.highest(access.grants(blocker)))
        .filter(role -> role.compareTo(Access.highest(actor.roles()).orElseThrow()) > 0)
        .ifPresent(role -> {
          throw ApiException.forbidden("role_too_high");
        });
    membership.filter(m -> m.status() == MembershipStatus.blocked).ifPresent(Membership::unblock);
    db.sql("delete from account_blocks where user_id = ?").param(targetId).update();
    audit.record(
        actor.userId(),
        AuditLog.Action.USER_UNBLOCKED,
        "user",
        targetId,
        scope.type().name(),
        scope.id());
  }

  /** Заблокированные, которыми управляет админ: выпускники его лицеев и сотрудники организации. */
  PageResponse<BlockedUser> list(int page, int size) {
    List<UUID> administered = Scopes.ids(scopes.administered());
    List<UUID> staffScopes =
        access.current().scopes(Role.SUPER_ADMIN).isEmpty()
            ? List.of()
            : Scopes.ids(scopes.managed());
    String from =
        """
         from users u
        left join account_blocks b on b.user_id = u.id
        left join memberships m on m.user_id = u.id
        left join generations g on g.id = m.generation_id
        where (b.user_id is not null or m.status = 'blocked')
          and (g.school_id = any(cast(string_to_array(:schools, ',') as uuid[]))
               or exists (select 1 from role_assignments r where r.user_id = u.id
                          and r.scope_id = any(cast(string_to_array(:staff, ',') as uuid[]))))
        """;
    record Row(UUID userId, Instant blockedAt) {}
    List<Row> rows =
        db.sql(
                "select u.id, b.blocked_at"
                    + from
                    + " order by b.blocked_at desc nulls last, u.id limit :size offset :offset")
            .param("schools", IdList.of(administered))
            .param("staff", IdList.of(staffScopes))
            .param("size", size)
            .param("offset", (long) page * size)
            .query((rs, row) -> {
              var blockedAt = rs.getTimestamp("blocked_at");
              return new Row(
                  rs.getObject("id", UUID.class), blockedAt == null ? null : blockedAt.toInstant());
            })
            .list();
    Map<UUID, String> fullNames = names.namesOf(rows.stream().map(Row::userId).toList());
    return new PageResponse<>(
        rows.stream()
            .map(r ->
                new BlockedUser(
                    r.userId(),
                    fullNames.getOrDefault(r.userId(), ""),
                    access
                        .of(r.userId())
                        .membership()
                        .map(m -> scopes.name(ScopeType.generation, m.generation().id()))
                        .orElse(null),
                    r.blockedAt()))
            .toList(),
        page,
        size,
        db.sql("select count(*)" + from)
            .param("schools", IdList.of(administered))
            .param("staff", IdList.of(staffScopes))
            .query(Long.class)
            .single());
  }

  /** Область, в которой actor старше target. */
  private Scope requireAuthority(Access actor, Access target) {
    Scope scope = commonScope(actor, target).orElseThrow(ApiException::notFound);
    if (target.userId().equals(actor.userId())) {
      throw ApiException.forbidden("own_account");
    }
    Role actorRole = Access.highest(actor.roles()).orElseThrow();
    if (Access.highest(access.grants(target.userId()))
        .filter(r -> r.compareTo(actorRole) >= 0)
        .isPresent()) {
      throw ApiException.forbidden("role_too_high");
    }
    return scope;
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
