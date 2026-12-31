package kz.mezun.auth;

import java.time.Duration;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import kz.mezun.common.ApiException;
import kz.mezun.common.RateLimiter;
import kz.mezun.membership.AccessService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
class Login {

  private static final Duration WINDOW = Duration.ofMinutes(15);
  private static final int FAILURES_PER_EMAIL = 10;
  private static final int FAILURES_PER_ADDRESS = 50;

  private static final Duration LONGEST_WAIT = Duration.ofSeconds(15);

  /**
   * Попытка засчитана, пока пароль проверяется. Без очереди полсотни одновременных входов из одного
   * лицея выглядели бы как полсотни неудач с одного адреса.
   */
  private final Semaphore checking = new Semaphore(PasswordConfig.AT_ONCE, true);

  private final UserRepository users;
  private final PasswordEncoder passwords;
  private final RateLimiter limiter;
  private final AccessService access;
  private final String unknownUserHash;

  Login(
      UserRepository users, PasswordEncoder passwords, RateLimiter limiter, AccessService access) {
    this.users = users;
    this.passwords = passwords;
    this.limiter = limiter;
    this.access = access;
    this.unknownUserHash = passwords.encode(SecretToken.generate());
  }

  /** Повторная проверка пароля перед необратимым действием. Лимит общий со входом. */
  void confirm(UUID userId, String password, String clientAddress) {
    String email = users.findById(userId).orElseThrow().email();
    if (!authenticate(email, password, clientAddress).equals(userId)) {
      throw new IllegalStateException();
    }
  }

  /** Проверяет пароль и блокировку, возвращает id пользователя. Считаются только неудачи. */
  UUID authenticate(String email, String password, String clientAddress) {
    if (!queue()) {
      throw ApiException.tooManyRequests(LONGEST_WAIT);
    }
    UUID userId;
    try {
      userId = verify(email, password, clientAddress);
    } finally {
      checking.release();
    }
    if (access.of(userId).isBlocked()) {
      throw ApiException.forbidden("account_blocked");
    }
    return userId;
  }

  private boolean queue() {
    try {
      return checking.tryAcquire(LONGEST_WAIT.toSeconds(), TimeUnit.SECONDS);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return false;
    }
  }

  private UUID verify(String email, String password, String clientAddress) {
    UUID byAddress = limiter.acquire("login-address", clientAddress, FAILURES_PER_ADDRESS, WINDOW);
    UUID byEmail =
        limiter.acquire("login-email", email.toLowerCase(Locale.ROOT), FAILURES_PER_EMAIL, WINDOW);
    Optional<User> user = users.findByEmail(email);
    // Для неизвестного email тоже считается хеш, иначе ответ пришёл бы заметно быстрее.
    boolean matches =
        passwords.matches(password, user.map(User::passwordHash).orElse(unknownUserHash));
    if (user.isEmpty() || !matches) {
      throw ApiException.unauthorized("bad_credentials");
    }
    limiter.release(byAddress);
    limiter.release(byEmail);
    return user.get().id();
  }
}
