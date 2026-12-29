package kz.mezun.moderation;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import kz.mezun.achievement.Achievement;
import kz.mezun.achievement.Achievements;
import kz.mezun.audit.AuditLog;
import kz.mezun.common.ApiException;
import kz.mezun.common.CurrentUser;
import kz.mezun.common.IdList;
import kz.mezun.common.PageResponse;
import kz.mezun.common.PersonalData;
import kz.mezun.common.RateLimiter;
import kz.mezun.membership.AccessService;
import kz.mezun.membership.Members;
import kz.mezun.membership.Scopes;
import kz.mezun.profile.Profiles;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Жалобы на профили и достижения. Разбирает админ лицея того, на кого жалуются. Автора жалобы админ
 * не видит, а жалобы на самого админа ему не показываются.
 */
@Service
class Reports implements PersonalData {

  private static final int PER_HOUR = 20;

  enum TargetType {
    user,
    achievement
  }

  enum Reason {
    spam,
    offensive,
    false_info,
    privacy,
    other
  }

  enum Status {
    open,
    accepted,
    dismissed
  }

  /** {@code achievement*} пусты у жалобы на профиль и у удалённого достижения. */
  record ReportView(
      UUID id,
      TargetType targetType,
      UUID targetId,
      UUID targetUserId,
      String targetName,
      boolean targetBlocked,
      @Schema(nullable = true) String achievementTitle,
      @Schema(nullable = true) Boolean achievementHidden,
      Reason reason,
      @Schema(nullable = true) String comment,
      Status status,
      Instant createdAt) {}

  private record Report(
      UUID id,
      UUID schoolId,
      TargetType targetType,
      UUID targetId,
      UUID targetUserId,
      Reason reason,
      @Nullable String comment,
      Status status,
      Instant createdAt) {}

  private static final String FOR_ADMIN =
      """
       from reports where school_id = any(cast(string_to_array(:schools, ',') as uuid[]))
         and target_user_id <> :admin
      """;

  private final JdbcClient db;
  private final Members members;
  private final Achievements achievements;
  private final AccessService access;
  private final Scopes scopes;
  private final Profiles profiles;
  private final RateLimiter limiter;
  private final AuditLog audit;

  Reports(
      JdbcClient db,
      Members members,
      Achievements achievements,
      AccessService access,
      Scopes scopes,
      Profiles profiles,
      RateLimiter limiter,
      AuditLog audit) {
    this.db = db;
    this.members = members;
    this.achievements = achievements;
    this.access = access;
    this.scopes = scopes;
    this.profiles = profiles;
    this.limiter = limiter;
    this.audit = audit;
  }

  /** Повторная жалоба на то же, пока первая не разобрана, ничего не добавляет. */
  void create(TargetType type, UUID targetId, Reason reason, @Nullable String comment) {
    UUID reporter = access.current().userId();
    UUID targetUser = type == TargetType.user ? targetId : achievements.visible(targetId).userId();
    UUID school = members.visible(targetUser).generation().school().id();
    if (targetUser.equals(reporter)) {
      throw ApiException.conflict("own_content");
    }
    limiter.acquire("report", reporter.toString(), PER_HOUR, Duration.ofHours(1));
    db.sql(
            """
            insert into reports
                (school_id, reporter_id, target_type, target_id, target_user_id, reason, comment)
            values (:school, :reporter, :type, :target, :targetUser, :reason,
                cast(:comment as text))
            on conflict do nothing
            """)
        .param("school", school)
        .param("reporter", reporter)
        .param("type", type.name())
        .param("target", targetId)
        .param("targetUser", targetUser)
        .param("reason", reason.name())
        .param("comment", comment)
        .update();
  }

  PageResponse<ReportView> list(boolean open, int page, int size) {
    String schools = IdList.of(Scopes.ids(scopes.administered()));
    String condition = FOR_ADMIN + (open ? " and status = 'open'" : " and status <> 'open'");
    List<Report> found =
        db.sql(
                "select *"
                    + condition
                    + (open ? " order by created_at, id" : " order by resolved_at desc, id")
                    + " limit :size offset :offset")
            .param("schools", schools)
            .param("admin", CurrentUser.id())
            .param("size", size)
            .param("offset", (long) page * size)
            .query((rs, row) ->
                new Report(
                    rs.getObject("id", UUID.class),
                    rs.getObject("school_id", UUID.class),
                    TargetType.valueOf(rs.getString("target_type")),
                    rs.getObject("target_id", UUID.class),
                    rs.getObject("target_user_id", UUID.class),
                    Reason.valueOf(rs.getString("reason")),
                    rs.getString("comment"),
                    Status.valueOf(rs.getString("status")),
                    rs.getTimestamp("created_at").toInstant()))
            .list();
    Map<UUID, String> names =
        profiles.namesOf(found.stream().map(Report::targetUserId).distinct().toList());
    Map<UUID, Achievement> targets =
        achievements.byIds(
            found.stream()
                .filter(r -> r.targetType() == TargetType.achievement)
                .map(Report::targetId)
                .toList());
    return new PageResponse<>(
        found.stream()
            .map(r -> {
              Achievement achievement = targets.get(r.targetId());
              return new ReportView(
                  r.id(),
                  r.targetType(),
                  r.targetId(),
                  r.targetUserId(),
                  names.getOrDefault(r.targetUserId(), ""),
                  access.of(r.targetUserId()).isBlocked(),
                  achievement == null ? null : achievement.title(),
                  achievement == null ? null : achievement.hidden(),
                  r.reason(),
                  r.comment(),
                  r.status(),
                  r.createdAt());
            })
            .toList(),
        page,
        size,
        db.sql("select count(*)" + condition)
            .param("schools", schools)
            .param("admin", CurrentUser.id())
            .query(Long.class)
            .single());
  }

  /** Скрыть достижение или заблокировать человека админ решает отдельно. */
  @Transactional
  void resolve(UUID id, boolean accepted) {
    UUID admin = CurrentUser.id();
    record Found(UUID schoolId, Status status) {}
    Found report =
        db.sql("select school_id, status" + FOR_ADMIN + " and id = :id for update")
            .param("schools", IdList.of(Scopes.ids(scopes.administered())))
            .param("admin", admin)
            .param("id", id)
            .query((rs, row) ->
                new Found(
                    rs.getObject("school_id", UUID.class), Status.valueOf(rs.getString("status"))))
            .optional()
            .orElseThrow(ApiException::notFound);
    if (report.status() != Status.open) {
      throw ApiException.conflict("report_resolved");
    }
    db.sql("update reports set status = ?, resolved_by = ?, resolved_at = now() where id = ?")
        .params((accepted ? Status.accepted : Status.dismissed).name(), admin, id)
        .update();
    audit.record(
        admin,
        accepted ? AuditLog.Action.REPORT_ACCEPTED : AuditLog.Action.REPORT_DISMISSED,
        "report",
        id,
        "school",
        report.schoolId());
  }

  @Override
  public String section() {
    return "reports";
  }

  /** Только отправленные. О жалобах на себя человек не узнаёт и из выгрузки. */
  @Override
  public Object export(UUID userId) {
    return db.sql(
            """
            select target_type as "targetType", reason, comment, status, created_at as "createdAt"
            from reports where reporter_id = ? order by created_at
            """)
        .param(userId)
        .query()
        .listOfRows();
  }

  /** Жалобы на человека удаляются, а отправленные им остаются без автора. */
  @Override
  public void delete(UUID userId) {
    db.sql("delete from reports where target_user_id = ?").param(userId).update();
    db.sql("update reports set reporter_id = null where reporter_id = ?").param(userId).update();
  }
}
