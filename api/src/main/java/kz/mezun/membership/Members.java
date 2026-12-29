package kz.mezun.membership;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import kz.mezun.common.ApiException;
import kz.mezun.organization.SchoolDirectory;
import kz.mezun.organization.SchoolInfo;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/** Подтверждённые выпускники лицея, без заблокированных. */
@Service
public class Members {

  private final AccessService access;
  private final SchoolDirectory directory;
  private final MembershipRepository memberships;
  private final JdbcClient db;

  Members(
      AccessService access,
      SchoolDirectory directory,
      MembershipRepository memberships,
      JdbcClient db) {
    this.access = access;
    this.directory = directory;
    this.memberships = memberships;
    this.db = db;
  }

  /** Чужой лицей не существует для просящего, а свой до подтверждения закрыт. */
  public List<UUID> visibleIn(UUID schoolId, @Nullable Integer graduationYear) {
    Access viewer = access.current();
    SchoolInfo school = directory.school(schoolId).orElseThrow(ApiException::notFound);
    if (!viewer.canViewAlumni(school)) {
      throw viewer.belongsTo(school)
          ? ApiException.forbidden("not_approved")
          : ApiException.notFound();
    }
    List<UUID> generations =
        directory.generationsOf(List.of(schoolId)).stream()
            .filter(g -> graduationYear == null || g.graduationYear() == graduationYear)
            .map(g -> g.id())
            .toList();
    if (generations.isEmpty()) {
      return List.of();
    }
    return db.sql(
            """
            select m.user_id from memberships m
            where m.generation_id in (:generations) and m.status = 'approved'
              and not exists (select 1 from account_blocks b where b.user_id = m.user_id)
            """)
        .param("generations", generations)
        .query(UUID.class)
        .list();
  }

  /** Членство выпускника, если его карту можно показать тому, кто спрашивает. */
  public MembershipInfo visible(UUID userId) {
    Access viewer = access.current();
    Access target = access.of(userId);
    return Optional.of(target)
        .filter(found -> !found.isBlocked())
        .flatMap(Access::membership)
        .filter(membership -> membership.status() == MembershipStatus.approved)
        .filter(membership -> viewer.canViewAlumni(membership.generation().school()))
        .orElseThrow(ApiException::notFound);
  }

  /** Чьи это членства. */
  public Map<UUID, UUID> usersOf(Collection<UUID> membershipIds) {
    return memberships.findAllById(membershipIds).stream()
        .collect(Collectors.toMap(Membership::id, Membership::userId));
  }

  public List<MembershipInfo> of(List<UUID> userIds) {
    var found = memberships.findByUserIdIn(userIds);
    var generations =
        directory.generations(found.stream().map(Membership::generationId).distinct().toList());
    return found.stream().map(m -> m.info(generations.get(m.generationId()))).toList();
  }
}
