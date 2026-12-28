package kz.mezun.membership;

import java.util.List;
import java.util.UUID;
import kz.mezun.common.ApiException;
import kz.mezun.common.CurrentUser;
import kz.mezun.organization.SchoolDirectory;
import kz.mezun.organization.SchoolInfo;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/** Читает права из базы при каждом обращении: смена роли или статуса действует сразу. */
@Service
public class AccessService {

  private final MembershipRepository memberships;
  private final SchoolDirectory directory;
  private final JdbcClient db;

  AccessService(MembershipRepository memberships, SchoolDirectory directory, JdbcClient db) {
    this.memberships = memberships;
    this.directory = directory;
    this.db = db;
  }

  /** Права того, кто делает запрос. Гость получает 401, заблокированный 403. */
  public Access current() {
    Access access = of(CurrentUser.id());
    if (access.isBlocked()) {
      throw ApiException.forbidden("account_blocked");
    }
    return access;
  }

  public Access of(UUID userId) {
    MembershipInfo membership = memberships.findByUserId(userId).map(this::info).orElse(null);
    boolean blocked =
        db.sql("select exists (select 1 from account_blocks where user_id = ?)")
            .param(userId)
            .query(Boolean.class)
            .single();
    return new Access(userId, membership, blocked, grants(userId));
  }

  List<RoleGrant> grants(UUID userId) {
    return db.sql("select role, scope_type, scope_id from role_assignments where user_id = ?")
        .param(userId)
        .query((rs, row) ->
            new RoleGrant(
                Role.valueOf(rs.getString("role")),
                ScopeType.valueOf(rs.getString("scope_type")),
                rs.getObject("scope_id", UUID.class)))
        .list();
  }

  UUID organizationOf(RoleGrant grant) {
    return switch (grant.scopeType()) {
      case organization -> grant.scopeId();
      case school -> directory.school(grant.scopeId()).map(SchoolInfo::organizationId).orElse(null);
      case generation ->
          directory
              .generation(grant.scopeId())
              .map(generation -> generation.school().organizationId())
              .orElse(null);
    };
  }

  private MembershipInfo info(Membership membership) {
    return membership.info(directory.generation(membership.generationId()).orElseThrow());
  }
}
