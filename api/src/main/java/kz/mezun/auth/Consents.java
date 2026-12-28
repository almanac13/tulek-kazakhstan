package kz.mezun.auth;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
class Consents {

  private final JdbcClient db;

  Consents(JdbcClient db) {
    this.db = db;
  }

  void accept(UUID userId, String version, Instant acceptedAt) {
    for (String type : List.of("personal_data", "age_18")) {
      db.sql(
              """
              insert into consents (user_id, consent_type, text_version, accepted_at)
              values (?, ?, ?, ?)
              """)
          .params(userId, type, version, Timestamp.from(acceptedAt))
          .update();
    }
  }

  List<Map<String, Object>> export(UUID userId) {
    return db.sql(
            """
            select consent_type as type, text_version as version, accepted_at as "acceptedAt"
            from consents where user_id = ? order by accepted_at, consent_type
            """)
        .param(userId)
        .query()
        .listOfRows();
  }

  void delete(UUID userId) {
    db.sql("delete from consents where user_id = ?").param(userId).update();
  }
}
