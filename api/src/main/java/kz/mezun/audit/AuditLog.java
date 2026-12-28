package kz.mezun.audit;

import java.util.UUID;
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
    NAME_CHANGED
  }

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
}
