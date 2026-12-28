package kz.mezun.auth;

import java.time.Duration;
import java.util.UUID;
import kz.mezun.common.ApiException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class PasswordResets {

  private static final Duration LINK_LIFETIME = Duration.ofHours(1);

  private final UserRepository users;
  private final PasswordEncoder passwords;
  private final AccountMail mail;
  private final JdbcClient db;
  private final ApplicationEventPublisher events;

  PasswordResets(
      UserRepository users,
      PasswordEncoder passwords,
      AccountMail mail,
      JdbcClient db,
      ApplicationEventPublisher events) {
    this.users = users;
    this.passwords = passwords;
    this.mail = mail;
    this.db = db;
    this.events = events;
  }

  /** Для неизвестного email молча ничего не делает. */
  @Transactional
  void request(String email, MailLocale locale) {
    users
        .findByEmail(email)
        .ifPresent(user -> {
          String token = SecretToken.generate();
          db.sql(
                  """
                  insert into password_resets (user_id, token_hash, expires_at)
                  values (?, ?, now() + make_interval(secs => ?))
                  """)
              .params(user.id(), SecretToken.hash(token), LINK_LIFETIME.toSeconds())
              .update();
          mail.resetPassword(user.email(), locale, token);
        });
  }

  /** Удаление строки делает ссылку одноразовой даже при одновременных запросах. */
  @Transactional
  void reset(String token, String newPassword) {
    UUID userId =
        db.sql(
                """
                delete from password_resets where token_hash = ? and expires_at > now()
                returning user_id
                """)
            .param(SecretToken.hash(token))
            .query(UUID.class)
            .optional()
            .orElseThrow(() -> ApiException.badRequest("link_invalid"));
    db.sql("delete from password_resets where user_id = ?").param(userId).update();
    users.findById(userId).orElseThrow().changePassword(passwords.encode(newPassword));
    events.publishEvent(new UserSessions.PasswordChanged(userId));
  }

  @Scheduled(fixedDelayString = "PT1H")
  @Transactional
  void purgeExpired() {
    db.sql("delete from password_resets where expires_at < now()").update();
  }
}
