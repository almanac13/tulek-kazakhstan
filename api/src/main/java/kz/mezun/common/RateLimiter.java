package kz.mezun.common;

import java.time.Duration;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Счётчик попыток в PostgreSQL, общий для всех экземпляров api.
 *
 * <p>Попытка записывается до проверки, поэтому параллельные запросы не обходят лимит. Если считать
 * нужно только неудачи, при успехе вызовите {@link #release}. Не вызывайте внутри транзакции: откат
 * стёр бы попытку.
 */
@Component
public class RateLimiter {

  private static final Duration LONGEST_WINDOW = Duration.ofHours(1);

  private final JdbcClient db;
  private final KeyedHash hash;

  RateLimiter(JdbcClient db, KeyedHash hash) {
    this.db = db;
    this.hash = hash;
  }

  @Transactional
  public UUID acquire(String bucket, String key, int limit, Duration window) {
    if (window.compareTo(LONGEST_WINDOW) > 0) {
      throw new IllegalArgumentException("Window is longer than attempts are kept");
    }
    byte[] keyHash = hash.hash("rate-limit", key);
    db.sql("select pg_advisory_xact_lock(hashtextextended(:bucket || encode(:key, 'hex'), 0))")
        .param("bucket", bucket)
        .param("key", keyHash)
        .query((rs, row) -> 0)
        .list();
    long used =
        db.sql(
                """
                select count(*) from rate_limit_attempts
                where bucket = :bucket and key_hash = :key
                  and occurred_at > clock_timestamp() - make_interval(secs => :window)
                """)
            .param("bucket", bucket)
            .param("key", keyHash)
            .param("window", window.toSeconds())
            .query(Long.class)
            .single();
    if (used >= limit) {
      throw ApiException.tooManyRequests(window);
    }
    return db.sql(
            """
            insert into rate_limit_attempts (bucket, key_hash) values (:bucket, :key) returning id
            """)
        .param("bucket", bucket)
        .param("key", keyHash)
        .query(UUID.class)
        .single();
  }

  @Transactional
  public void release(UUID attempt) {
    db.sql("delete from rate_limit_attempts where id = ?").param(attempt).update();
  }

  @Scheduled(fixedDelayString = "PT15M")
  @Transactional
  void purge() {
    db.sql("delete from rate_limit_attempts where occurred_at < now() - interval '1 hour'")
        .update();
  }
}
