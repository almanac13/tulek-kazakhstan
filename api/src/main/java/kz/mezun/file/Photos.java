package kz.mezun.file;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;

/**
 * Фото в закрытом бакете. Наружу файл отдаёт только api после проверки прав.
 *
 * <p>Порядок: {@link #upload} вне транзакции, затем {@link #attach} в транзакции владельца. Файл,
 * который не привязали или от которого отказались, удаляется позже сам.
 */
@Service
public class Photos {

  public static final String CONTENT_TYPE = "image/jpeg";
  private static final Logger log = LoggerFactory.getLogger(Photos.class);
  private static final Duration UPLOAD_GRACE = Duration.ofMinutes(10);

  record Orphaned(UUID id) {}

  private final PhotoProcessor processor;
  private final S3Client s3;
  private final String bucket;
  private final JdbcClient db;
  private final ApplicationEventPublisher events;

  Photos(
      PhotoProcessor processor,
      S3Client s3,
      StorageProperties properties,
      JdbcClient db,
      ApplicationEventPublisher events) {
    this.processor = processor;
    this.s3 = s3;
    this.bucket = properties.bucket();
    this.db = db;
    this.events = events;
  }

  public UUID upload(byte[] original) {
    byte[] photo = processor.process(original);
    UUID id =
        db.sql("insert into files (content_type, size_bytes) values (?, ?) returning id")
            .params(CONTENT_TYPE, photo.length)
            .query(UUID.class)
            .single();
    s3.putObject(
        put -> put.bucket(bucket).key(id.toString()).contentType(CONTENT_TYPE),
        RequestBody.fromBytes(photo));
    return id;
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void attach(UUID id) {
    db.sql("update files set orphaned_at = null where id = ?").param(id).update();
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void discard(UUID id) {
    db.sql("update files set orphaned_at = now() where id = ?").param(id).update();
    events.publishEvent(new Orphaned(id));
  }

  public byte[] read(UUID id) {
    return s3.getObjectAsBytes(get -> get.bucket(bucket).key(id.toString())).asByteArray();
  }

  @Async
  @TransactionalEventListener
  void on(Orphaned event) {
    delete(event.id());
  }

  /** Повторяет неудачные удаления и убирает незавершённые загрузки. */
  @Scheduled(fixedDelayString = "PT1H")
  void purge() {
    List<UUID> ids =
        db.sql(
                """
                select id from files
                where orphaned_at < now() - make_interval(secs => ?) limit 1000
                """)
            .param(UPLOAD_GRACE.toSeconds())
            .query(UUID.class)
            .list();
    ids.forEach(this::delete);
  }

  private void delete(UUID id) {
    try {
      s3.deleteObject(delete -> delete.bucket(bucket).key(id.toString()));
      db.sql("delete from files where id = ? and orphaned_at is not null").param(id).update();
    } catch (SdkException e) {
      log.warn("Could not delete file {}, will retry: {}", id, e.getClass().getSimpleName());
    }
  }
}
