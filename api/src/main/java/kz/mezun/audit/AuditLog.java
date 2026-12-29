package kz.mezun.audit;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import kz.mezun.common.IdList;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Только идентификаторы, без личных данных. Запись живёт в той же транзакции, что и действие. */
@Service
public class AuditLog {

  public enum Action {
    APPLICATION_APPROVED,
    APPLICATION_REJECTED,
    ACCESS_CODE_ROTATED,
    USER_BLOCKED,
    ROLE_GRANTED,
    ROLE_REVOKED,
    NAME_CHANGED,
    USER_UNBLOCKED,
    INVITATION_SENT,
    INVITATION_CANCELLED,
    NEWS_CREATED,
    NEWS_UPDATED,
    EVENT_CREATED,
    EVENT_UPDATED,
    EVENT_CANCELLED,
    CAMPAIGN_CREATED,
    CAMPAIGN_UPDATED,
    ACHIEVEMENT_HIDDEN,
    ACHIEVEMENT_RESTORED,
    REPORT_ACCEPTED,
    REPORT_DISMISSED
  }

  /** {@code actorId} пуст у приглашения первого SUPER_ADMIN. */
  public record Entry(
      UUID id,
      @Nullable UUID actorId,
      Action action,
      String targetType,
      UUID targetId,
      UUID scopeId,
      Instant createdAt) {}

  private static final String IN_SCOPES =
      """
       from audit_log where scope_id = any(cast(string_to_array(:scopes, ',') as uuid[]))
         and (cast(:action as text) is null or action = :action)
      """;

  private final JdbcClient db;

  AuditLog(JdbcClient db) {
    this.db = db;
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void record(
      UUID actorId,
      Action action,
      String targetType,
      UUID targetId,
      String scopeType,
      UUID scopeId) {
    db.sql(
            """
            insert into audit_log (actor_id, action, target_type, target_id, scope_type, scope_id)
            values (?, ?, ?, ?, ?, ?)
            """)
        .params(actorId, action.name(), targetType, targetId, scopeType, scopeId)
        .update();
  }

  /** Записи областей, новые сверху. Права проверяет вызывающий модуль. */
  public List<Entry> find(Collection<UUID> scopes, @Nullable Action action, int page, int size) {
    return bind(
            "select *"
                + IN_SCOPES
                + " order by created_at desc, id desc limit :size offset :offset",
            scopes,
            action)
        .param("size", size)
        .param("offset", (long) page * size)
        .query((rs, row) ->
            new Entry(
                rs.getObject("id", UUID.class),
                rs.getObject("actor_id", UUID.class),
                Action.valueOf(rs.getString("action")),
                rs.getString("target_type"),
                rs.getObject("target_id", UUID.class),
                rs.getObject("scope_id", UUID.class),
                rs.getTimestamp("created_at").toInstant()))
        .list();
  }

  public long count(Collection<UUID> scopes, @Nullable Action action) {
    return bind("select count(*)" + IN_SCOPES, scopes, action).query(Long.class).single();
  }

  private JdbcClient.StatementSpec bind(
      String sql, Collection<UUID> scopes, @Nullable Action action) {
    return db.sql(sql)
        .param("scopes", IdList.of(scopes))
        .param("action", action == null ? null : action.name());
  }
}
