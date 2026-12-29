package kz.mezun.membership;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import kz.mezun.organization.GenerationInfo;
import kz.mezun.organization.SchoolInfo;

/**
 * Права одного человека: статус, роли и области. Единственное место, где они сопоставляются.
 *
 * <p>Роль AMBASSADOR действует только вместе с членством approved. SCHOOL_ADMIN и SUPER_ADMIN
 * членства не требуют: это могут быть сотрудники, а не выпускники.
 */
public final class Access {

  private final UUID userId;
  private final MembershipInfo membership;
  private final boolean blocked;
  private final List<RoleGrant> roles;

  Access(UUID userId, MembershipInfo membership, boolean accountBlocked, List<RoleGrant> granted) {
    this.userId = userId;
    this.membership = membership;
    this.blocked = accountBlocked || hasStatus(membership, MembershipStatus.blocked);
    this.roles =
        blocked
            ? List.of()
            : granted.stream()
                .filter(grant ->
                    grant.role() != Role.AMBASSADOR
                        || hasStatus(membership, MembershipStatus.approved))
                .toList();
  }

  public UUID userId() {
    return userId;
  }

  public Optional<MembershipInfo> membership() {
    return Optional.ofNullable(membership);
  }

  public boolean isBlocked() {
    return blocked;
  }

  public List<RoleGrant> roles() {
    return roles;
  }

  public boolean isApproved() {
    return hasStatus(membership, MembershipStatus.approved);
  }

  /** Может разбирать заявки хотя бы одного выпуска. */
  public boolean isReviewer() {
    return !roles.isEmpty();
  }

  public boolean canReview(GenerationInfo generation) {
    return holds(Role.AMBASSADOR, generation.id()) || canAdminister(generation.school());
  }

  public boolean canAdminister(SchoolInfo school) {
    return holds(Role.SCHOOL_ADMIN, school.id())
        || holds(Role.SUPER_ADMIN, school.organizationId());
  }

  /** Список выпускников лицея: подтверждённые выпускники этого лицея и его админы. */
  public boolean canViewAlumni(SchoolInfo school) {
    return canAdminister(school)
        || (hasStatus(membership, MembershipStatus.approved) && belongsTo(school));
  }

  /** Подал заявку в этот лицей, даже если её ещё не подтвердили. */
  public boolean belongsTo(SchoolInfo school) {
    return membership != null && membership.generation().school().id().equals(school.id());
  }

  List<UUID> scopes(Role role) {
    return roles.stream().filter(grant -> grant.role() == role).map(RoleGrant::scopeId).toList();
  }

  private boolean holds(Role role, UUID scopeId) {
    return roles.stream()
        .anyMatch(grant -> grant.role() == role && grant.scopeId().equals(scopeId));
  }

  private static boolean hasStatus(MembershipInfo membership, MembershipStatus status) {
    return membership != null && membership.status() == status;
  }

  static Optional<Role> highest(Collection<RoleGrant> grants) {
    return grants.stream().map(RoleGrant::role).max(Role::compareTo);
  }
}
