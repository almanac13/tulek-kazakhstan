package kz.mezun.fund;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import kz.mezun.common.IdList;
import kz.mezun.common.PersonalData;
import kz.mezun.membership.ScopeType;
import kz.mezun.membership.Scopes;
import kz.mezun.membership.UserBlocked;
import org.jspecify.annotations.Nullable;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Таблицы fund_campaigns и fund_interests. */
@Repository
class CampaignStore implements PersonalData {

  record Details(
      String title,
      String description,
      long goalKzt,
      long raisedKzt,
      boolean completed,
      @Nullable LocalDate reportedAt) {}

  record Interest(UUID userId, @Nullable String comment, Instant createdAt) {}

  private static final String SELECT =
      """
      select c.*, i.user_id is not null as interested, i.comment,
          (select count(*) from fund_interests n where n.campaign_id = c.id) as interested_count
      from fund_campaigns c
      left join fund_interests i on i.campaign_id = c.id and i.user_id = :user
      where c.scope_id = any(cast(string_to_array(:scopes, ',') as uuid[]))
      """;

  private final JdbcClient db;

  CampaignStore(JdbcClient db) {
    this.db = db;
  }

  /** Сначала те, что ещё собирают. */
  List<Campaign> list(Collection<UUID> scopes, UUID viewer, int page, int size) {
    return db.sql(SELECT + " order by c.status, c.created_at desc, c.id limit :size offset :offset")
        .param("scopes", IdList.of(scopes))
        .param("user", viewer)
        .param("size", size)
        .param("offset", (long) page * size)
        .query((rs, row) -> map(rs))
        .list();
  }

  long count(Collection<UUID> scopes) {
    return db.sql(
            """
            select count(*) from fund_campaigns
            where scope_id = any(cast(string_to_array(?, ',') as uuid[]))
            """)
        .param(IdList.of(scopes))
        .query(Long.class)
        .single();
  }

  Optional<Campaign> find(UUID id, Collection<UUID> scopes, UUID viewer) {
    return db.sql(SELECT + " and c.id = :id")
        .param("id", id)
        .param("scopes", IdList.of(scopes))
        .param("user", viewer)
        .query((rs, row) -> map(rs))
        .optional();
  }

  UUID create(Scopes.Scope scope, UUID creator, Details details) {
    return bind(
            """
            insert into fund_campaigns (organization_id, scope_type, scope_id, created_by,
                title, description, goal_kzt, raised_kzt, status, reported_at)
            values (:organization, :scopeType, :scope, :creator,
                :title, :description, :goal, :raised, :status, cast(:reportedAt as date))
            returning id
            """,
            details)
        .param("organization", scope.organizationId())
        .param("scopeType", scope.type().name())
        .param("scope", scope.id())
        .param("creator", creator)
        .query(UUID.class)
        .single();
  }

  void update(UUID id, Details details) {
    bind(
            """
            update fund_campaigns set title = :title, description = :description,
                goal_kzt = :goal, raised_kzt = :raised, status = :status,
                reported_at = cast(:reportedAt as date)
            where id = :id
            """,
            details)
        .param("id", id)
        .update();
  }

  private JdbcClient.StatementSpec bind(String sql, Details details) {
    return db.sql(sql)
        .param("title", details.title())
        .param("description", details.description())
        .param("goal", details.goalKzt())
        .param("raised", details.raisedKzt())
        .param("status", details.completed() ? "completed" : "active")
        .param("reportedAt", details.reportedAt());
  }

  /** Повторный отклик меняет только комментарий. */
  void saveInterest(UUID campaignId, UUID userId, @Nullable String comment) {
    db.sql(
            """
            insert into fund_interests (campaign_id, user_id, comment)
            values (:campaign, :user, cast(:comment as text))
            on conflict (campaign_id, user_id) do update set comment = excluded.comment
            """)
        .param("campaign", campaignId)
        .param("user", userId)
        .param("comment", comment)
        .update();
  }

  void removeInterest(UUID campaignId, UUID userId) {
    db.sql("delete from fund_interests where campaign_id = ? and user_id = ?")
        .params(campaignId, userId)
        .update();
  }

  /** Заблокированный не числится среди желающих помочь. Работает в транзакции блокировки. */
  @EventListener
  void on(UserBlocked event) {
    delete(event.userId());
  }

  List<Interest> interests(UUID campaignId, int page, int size) {
    return db.sql(
            """
            select user_id, comment, created_at from fund_interests
            where campaign_id = ? order by created_at desc, user_id limit ? offset ?
            """)
        .params(campaignId, size, (long) page * size)
        .query((rs, row) ->
            new Interest(
                rs.getObject("user_id", UUID.class),
                rs.getString("comment"),
                rs.getTimestamp("created_at").toInstant()))
        .list();
  }

  private static Campaign map(ResultSet rs) throws SQLException {
    return new Campaign(
        rs.getObject("id", UUID.class),
        ScopeType.valueOf(rs.getString("scope_type")),
        rs.getObject("scope_id", UUID.class),
        rs.getString("title"),
        rs.getString("description"),
        rs.getLong("goal_kzt"),
        rs.getLong("raised_kzt"),
        rs.getString("status").equals("completed"),
        rs.getObject("reported_at", LocalDate.class),
        rs.getInt("interested_count"),
        rs.getBoolean("interested"),
        rs.getString("comment"));
  }

  record Export(List<Map<String, Object>> interests, List<Map<String, Object>> created) {}

  @Override
  public String section() {
    return "fund";
  }

  @Override
  public Object export(UUID userId) {
    return new Export(
        rows(
            """
            select c.title, i.comment, i.created_at as "createdAt"
            from fund_interests i join fund_campaigns c on c.id = i.campaign_id
            where i.user_id = ? order by i.created_at
            """,
            userId),
        rows(
            """
            select title, created_at as "createdAt" from fund_campaigns
            where created_by = ? order by created_at
            """,
            userId));
  }

  private List<Map<String, Object>> rows(String sql, UUID userId) {
    return db.sql(sql).param(userId).query().listOfRows();
  }

  /** Сами проекты принадлежат лицею и остаются. */
  @Override
  public void delete(UUID userId) {
    db.sql("delete from fund_interests where user_id = ?").param(userId).update();
  }
}
