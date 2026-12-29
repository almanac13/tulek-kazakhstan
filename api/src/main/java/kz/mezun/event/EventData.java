package kz.mezun.event;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import kz.mezun.common.PersonalData;
import kz.mezun.membership.UserBlocked;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Отметки и созданные ивенты одного человека. */
@Component
class EventData implements PersonalData {

  record Export(List<Map<String, Object>> rsvps, List<Map<String, Object>> created) {}

  private final JdbcClient db;

  EventData(JdbcClient db) {
    this.db = db;
  }

  /** Заблокированный не занимает место. Работает в транзакции блокировки. */
  @EventListener
  void on(UserBlocked event) {
    db.sql(
            """
            update event_rsvps r set status = 'cancelled' from events e
            where e.id = r.event_id and e.starts_at > now()
              and r.user_id = ? and r.status = 'going'
            """)
        .param(event.userId())
        .update();
  }

  @Override
  public String section() {
    return "events";
  }

  @Override
  public Object export(UUID userId) {
    return new Export(
        rows(
            """
            select e.title, e.starts_at as "startsAt", r.status, r.created_at as "createdAt"
            from event_rsvps r join events e on e.id = r.event_id
            where r.user_id = ? order by e.starts_at
            """,
            userId),
        rows(
            """
            select title, starts_at as "startsAt", created_at as "createdAt" from events
            where created_by = ? order by created_at
            """,
            userId));
  }

  private List<Map<String, Object>> rows(String sql, UUID userId) {
    return db.sql(sql).param(userId).query().listOfRows();
  }

  /** Сами ивенты принадлежат лицею и остаются. */
  @Override
  public void delete(UUID userId) {
    db.sql("delete from event_rsvps where user_id = ?").param(userId).update();
  }
}
