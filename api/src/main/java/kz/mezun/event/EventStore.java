package kz.mezun.event;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import kz.mezun.common.IdList;
import kz.mezun.membership.ScopeType;
import kz.mezun.membership.Scopes;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Таблицы events и event_rsvps. */
@Repository
class EventStore {

  enum Period {
    upcoming,
    past
  }

  record Filter(@Nullable ScopeType scopeType, Period period, boolean onlyMine) {}

  record Details(
      String title,
      String description,
      Instant startsAt,
      String place,
      @Nullable Integer capacity) {}

  private static final String SELECT =
      """
      select e.*,
          (select count(*) from event_rsvps r
           where r.event_id = e.id and r.status = 'going') as going_count,
          exists (select 1 from event_rsvps r
                  where r.event_id = e.id and r.user_id = :user and r.status = 'going') as going
      """;

  private static final String MATCHES =
      """
      from events e
      where e.scope_id = any(cast(string_to_array(:scopes, ',') as uuid[]))
        and (cast(:scopeType as text) is null or e.scope_type = :scopeType)
        and (e.starts_at > now()) = :upcoming
        and (not :onlyMine or exists (
            select 1 from event_rsvps r
            where r.event_id = e.id and r.user_id = :user and r.status = 'going'))
      """;

  private final JdbcClient db;

  EventStore(JdbcClient db) {
    this.db = db;
  }

  /** Предстоящие начинаются с ближайшего, прошедшие с последнего. */
  List<Event> search(Collection<UUID> scopes, UUID viewer, Filter filter, int page, int size) {
    String order = filter.period() == Period.upcoming ? "asc" : "desc";
    return bind(
            SELECT
                + MATCHES
                + " order by e.starts_at "
                + order
                + ", e.id limit :size offset :offset",
            scopes,
            viewer,
            filter)
        .param("size", size)
        .param("offset", (long) page * size)
        .query((rs, row) -> map(rs))
        .list();
  }

  long count(Collection<UUID> scopes, UUID viewer, Filter filter) {
    return bind("select count(*) " + MATCHES, scopes, viewer, filter).query(Long.class).single();
  }

  private JdbcClient.StatementSpec bind(
      String sql, Collection<UUID> scopes, UUID viewer, Filter filter) {
    return db.sql(sql)
        .param("scopes", IdList.of(scopes))
        .param("user", viewer)
        .param("scopeType", filter.scopeType() == null ? null : filter.scopeType().name())
        .param("upcoming", filter.period() == Period.upcoming)
        .param("onlyMine", filter.onlyMine());
  }

  Optional<Event> find(UUID id, Collection<UUID> scopes, UUID viewer) {
    return db.sql(
            SELECT
                + """
                from events e
                where e.id = :id and e.scope_id = any(cast(string_to_array(:scopes, ',') as uuid[]))
                """)
        .param("id", id)
        .param("scopes", IdList.of(scopes))
        .param("user", viewer)
        .query((rs, row) -> map(rs))
        .optional();
  }

  /**
   * Блокирует ивент до конца транзакции. Все, кто меняет число участников или мест, сначала берут
   * эту блокировку, а считают участников после неё, поэтому последнее место достаётся одному.
   */
  @Transactional(propagation = Propagation.MANDATORY)
  public void lock(UUID id) {
    db.sql("select id from events where id = ? for update").param(id).query(UUID.class).optional();
  }

  UUID create(Scopes.Scope scope, UUID creator, Details details) {
    return bind(
            """
            insert into events (organization_id, scope_type, scope_id, created_by,
                title, description, starts_at, place, capacity)
            values (:organization, :scopeType, :scope, :creator,
                :title, :description, :startsAt, :place, cast(:capacity as integer))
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
            update events set title = :title, description = :description, starts_at = :startsAt,
                place = :place, capacity = cast(:capacity as integer)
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
        .param("startsAt", Timestamp.from(details.startsAt()))
        .param("place", details.place())
        .param("capacity", details.capacity());
  }

  void cancel(UUID id) {
    db.sql("update events set cancelled_at = now() where id = ?").param(id).update();
  }

  void setGoing(UUID eventId, UUID userId, boolean going) {
    if (going) {
      db.sql(
              """
              insert into event_rsvps (event_id, user_id, status) values (?, ?, 'going')
              on conflict (event_id, user_id) do update set status = 'going', created_at = now()
              """)
          .params(eventId, userId)
          .update();
    } else {
      db.sql("update event_rsvps set status = 'cancelled' where event_id = ? and user_id = ?")
          .params(eventId, userId)
          .update();
    }
  }

  private static Event map(ResultSet rs) throws SQLException {
    return new Event(
        rs.getObject("id", UUID.class),
        ScopeType.valueOf(rs.getString("scope_type")),
        rs.getObject("scope_id", UUID.class),
        rs.getString("title"),
        rs.getString("description"),
        rs.getTimestamp("starts_at").toInstant(),
        rs.getString("place"),
        rs.getObject("capacity", Integer.class),
        rs.getTimestamp("cancelled_at") != null,
        rs.getInt("going_count"),
        rs.getBoolean("going"));
  }
}
