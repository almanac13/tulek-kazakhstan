package kz.mezun.auth;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import kz.mezun.common.ApiException;
import kz.mezun.membership.Applications;
import kz.mezun.profile.Profiles;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class Registrations {

  private static final Duration LINK_LIFETIME = Duration.ofHours(24);

  record NewRegistration(
      String email,
      String password,
      String fullName,
      UUID generationId,
      String className,
      String consentVersion,
      MailLocale locale) {

    @Override
    public String toString() {
      return "NewRegistration";
    }
  }

  private final RegistrationRepository registrations;
  private final UserRepository users;
  private final PasswordEncoder passwords;
  private final AccountMail mail;
  private final Profiles profiles;
  private final Applications applications;
  private final JdbcClient db;

  Registrations(
      RegistrationRepository registrations,
      UserRepository users,
      PasswordEncoder passwords,
      AccountMail mail,
      Profiles profiles,
      Applications applications,
      JdbcClient db) {
    this.registrations = registrations;
    this.users = users;
    this.passwords = passwords;
    this.mail = mail;
    this.profiles = profiles;
    this.applications = applications;
    this.db = db;
  }

  /** Снаружи не видно, занят ли email: ответ одинаковый, пароль хешируется в обоих случаях. */
  @Transactional
  void register(NewRegistration request) {
    String passwordHash = passwords.encode(request.password());
    Optional<User> existing = users.findByEmail(request.email());
    if (existing.isPresent()) {
      mail.alreadyRegistered(existing.get().email(), request.locale());
      return;
    }
    String token = SecretToken.generate();
    Instant now = Instant.now();
    registrations.save(
        new Registration(
            request.email(),
            passwordHash,
            request.fullName(),
            request.generationId(),
            request.className(),
            request.consentVersion(),
            SecretToken.hash(token),
            now,
            now.plus(LINK_LIFETIME)));
    mail.verifyEmail(request.email(), request.locale(), token);
  }

  /**
   * Создаёт пользователя, профиль, согласия и заявку ровно из той регистрации, чья ссылка открыта.
   */
  @Transactional
  void confirm(String token) {
    Registration registration =
        registrations
            .findByTokenHashAndExpiresAtAfter(SecretToken.hash(token), Instant.now())
            .filter(found -> users.findByEmail(found.email()).isEmpty())
            .orElseThrow(() -> ApiException.badRequest("link_invalid"));
    User user =
        users.saveAndFlush(
            new User(registration.email(), registration.passwordHash(), Instant.now()));
    profiles.create(user.id(), registration.fullName());
    for (String type : List.of("personal_data", "age_18")) {
      db.sql(
              """
              insert into consents (user_id, consent_type, text_version, accepted_at)
              values (?, ?, ?, ?)
              """)
          .params(
              user.id(),
              type,
              registration.consentVersion(),
              Timestamp.from(registration.createdAt()))
          .update();
    }
    applications.submitFirst(user.id(), registration.generationId(), registration.className());
    registrations.deleteByEmail(registration.email());
  }

  /** Личные данные из неподтверждённых регистраций долго не хранятся. */
  @Scheduled(fixedDelayString = "PT1H")
  @Transactional
  void purgeExpired() {
    registrations.deleteExpired(Instant.now());
  }
}
