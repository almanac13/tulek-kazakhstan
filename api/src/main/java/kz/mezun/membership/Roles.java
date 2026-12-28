package kz.mezun.membership;

import java.util.List;
import java.util.UUID;
import kz.mezun.audit.AuditLog;
import kz.mezun.common.ApiException;
import kz.mezun.organization.SchoolDirectory;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Назначение и снятие ролей. Доступно только SUPER_ADMIN своей организации. */
@Service
public class Roles {

  public record Assignment(UUID userId, RoleGrant grant, String scopeName) {}

  private final AccessService access;
  private final SchoolDirectory directory;
  private final JdbcClient db;
  private final AuditLog audit;
  private final ApplicationEventPublisher events;

  Roles(
      AccessService access,
      SchoolDirectory directory,
      JdbcClient db,
      AuditLog audit,
      ApplicationEventPublisher events) {
    this.access = access;
    this.directory = directory;
    this.db = db;
    this.audit = audit;
    this.events = events;
  }

  public static ScopeType scopeTypeOf(Role role) {
    return switch (role) {
      case AMBASSADOR -> ScopeType.generation;
      case SCHOOL_ADMIN -> ScopeType.school;
      case SUPER_ADMIN -> ScopeType.organization;
    };
  }

  public List<Assignment> list() {
    requireSuperAdmin();
    return db
        .sql("select user_id, role, scope_type, scope_id from role_assignments order by created_at")
        .query((rs, row) ->
            new Assignment(
                rs.getObject("user_id", UUID.class),
                new RoleGrant(
                    Role.valueOf(rs.getString("role")),
                    ScopeType.valueOf(rs.getString("scope_type")),
                    rs.getObject("scope_id", UUID.class)),
                ""))
        .list()
        .stream()
        .filter(assignment -> isManaged(assignment.grant()))
        .map(a -> new Assignment(a.userId(), a.grant(), scopeName(a.grant())))
        .toList();
  }

  /** SUPER_ADMIN управляет этой областью. Иначе 403, а для чужой области 404. */
  public RoleGrant requireManaged(Role role, UUID scopeId) {
    requireSuperAdmin();
    var grant = new RoleGrant(role, scopeTypeOf(role), scopeId);
    if (!isManaged(grant)) {
      throw ApiException.notFound();
    }
    return grant;
  }

  public boolean isManaged(RoleGrant grant) {
    UUID organization = access.organizationOf(grant);
    return organization != null && access.current().scopes(Role.SUPER_ADMIN).contains(organization);
  }

  public String scopeName(RoleGrant grant) {
    return switch (grant.scopeType()) {
      case organization -> directory.organizationName(grant.scopeId()).orElse("");
      case school -> directory.school(grant.scopeId()).map(s -> s.name()).orElse("");
      case generation ->
          directory
              .generation(grant.scopeId())
              .map(g -> g.school().name() + ", " + g.graduationYear())
              .orElse("");
    };
  }

  @Transactional
  public void grant(UUID userId, Role role, UUID scopeId) {
    RoleGrant grant = requireManaged(role, scopeId);
    UUID actor = access.current().userId();
    if (actor.equals(userId)) {
      throw ApiException.forbidden("own_account");
    }
    Access target = access.of(userId);
    if (target.isBlocked()) {
      throw ApiException.conflict("target_blocked");
    }
    if (role == Role.AMBASSADOR
        && target
            .membership()
            .filter(m -> m.status() == MembershipStatus.approved)
            .filter(m -> m.generation().id().equals(scopeId))
            .isEmpty()) {
      throw ApiException.conflict("ambassador_not_member");
    }
    assign(userId, grant, actor);
  }

  /** Роль по принятому приглашению. Права пригласившего проверяются заново. */
  @Transactional(propagation = Propagation.MANDATORY)
  public void grantInvited(UUID userId, RoleGrant grant, @Nullable UUID invitedBy) {
    UUID organization = access.organizationOf(grant);
    lockOrganization(organization);
    boolean valid =
        invitedBy == null
            ? !hasSuperAdmin(organization)
            : access.of(invitedBy).scopes(Role.SUPER_ADMIN).contains(organization);
    if (!valid) {
      throw ApiException.badRequest("link_invalid");
    }
    assign(userId, grant, invitedBy);
  }

  /** Свою роль снять нельзя, поэтому в организации всегда остаётся хотя бы один SUPER_ADMIN. */
  @Transactional
  public void revoke(UUID userId, Role role, UUID scopeId) {
    RoleGrant grant = requireManaged(role, scopeId);
    if (access.current().userId().equals(userId)) {
      throw ApiException.forbidden("own_account");
    }
    lockOrganization(access.organizationOf(grant));
    // Пока ждали блокировку, роль могли снять у нас самих.
    requireManaged(role, scopeId);
    int deleted =
        db.sql("delete from role_assignments where user_id = ? and role = ? and scope_id = ?")
            .params(userId, role.name(), scopeId)
            .update();
    if (deleted == 0) {
      throw ApiException.notFound();
    }
    record(AuditLog.Action.ROLE_REVOKED, access.current().userId(), userId, grant);
    events.publishEvent(new RolesChanged(userId));
  }

  /** Удаляет роли вместе с аккаунтом. Последний SUPER_ADMIN сначала назначает другого. */
  @Transactional(propagation = Propagation.MANDATORY)
  void removeAll(UUID userId) {
    for (RoleGrant grant : access.grants(userId)) {
      if (grant.role() == Role.SUPER_ADMIN) {
        lockOrganization(grant.scopeId());
        boolean others =
            db.sql(
                    """
                    select exists (
                        select 1 from role_assignments r
                        where r.role = 'SUPER_ADMIN' and r.scope_id = ? and r.user_id <> ?
                          and not exists (
                              select 1 from account_blocks b where b.user_id = r.user_id))
                    """)
                .params(grant.scopeId(), userId)
                .query(Boolean.class)
                .single();
        if (!others) {
          throw ApiException.conflict("last_super_admin");
        }
      }
    }
    db.sql("delete from role_assignments where user_id = ?").param(userId).update();
  }

  public boolean hasSuperAdmin(UUID organizationId) {
    return db.sql(
            """
            select exists (select 1 from role_assignments
                           where role = 'SUPER_ADMIN' and scope_id = ?)
            """)
        .param(organizationId)
        .query(Boolean.class)
        .single();
  }

  private void assign(UUID userId, RoleGrant grant, @Nullable UUID actor) {
    int inserted =
        db.sql(
                """
                insert into role_assignments (user_id, role, scope_type, scope_id, granted_by)
                values (:user, :role, :scopeType, :scope, cast(:actor as uuid))
                on conflict do nothing
                """)
            .param("user", userId)
            .param("role", grant.role().name())
            .param("scopeType", grant.scopeType().name())
            .param("scope", grant.scopeId())
            .param("actor", actor)
            .update();
    if (inserted == 0) {
      throw ApiException.conflict("role_exists");
    }
    record(AuditLog.Action.ROLE_GRANTED, actor, userId, grant);
    events.publishEvent(new RolesChanged(userId));
  }

  private void record(AuditLog.Action action, @Nullable UUID actor, UUID userId, RoleGrant grant) {
    audit.record(actor, action, "user", userId, grant.scopeType().name(), grant.scopeId());
  }

  private void requireSuperAdmin() {
    if (access.current().scopes(Role.SUPER_ADMIN).isEmpty()) {
      throw ApiException.forbidden("not_super_admin");
    }
  }

  private void lockOrganization(UUID organizationId) {
    db.sql("select id from organizations where id = ? for update")
        .param(organizationId)
        .query(UUID.class)
        .single();
  }
}
