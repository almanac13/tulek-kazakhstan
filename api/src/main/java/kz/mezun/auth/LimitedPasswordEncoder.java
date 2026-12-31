package kz.mezun.auth;

import java.util.concurrent.Semaphore;
import java.util.function.Supplier;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Argon2 намеренно занимает 16 МБ на каждый пароль. Если двести человек войдут одновременно, памяти
 * не хватит всему api, поэтому пароли считаются по нескольку сразу, остальные ждут очереди.
 */
class LimitedPasswordEncoder implements PasswordEncoder {

  private final PasswordEncoder delegate;
  private final Semaphore slots;

  LimitedPasswordEncoder(PasswordEncoder delegate, int atOnce) {
    this.delegate = delegate;
    this.slots = new Semaphore(atOnce, true);
  }

  @Override
  public String encode(CharSequence rawPassword) {
    return inTurn(() -> delegate.encode(rawPassword));
  }

  @Override
  public boolean matches(CharSequence rawPassword, String encodedPassword) {
    return inTurn(() -> delegate.matches(rawPassword, encodedPassword));
  }

  @Override
  public boolean upgradeEncoding(String encodedPassword) {
    return delegate.upgradeEncoding(encodedPassword);
  }

  private <T> T inTurn(Supplier<T> work) {
    slots.acquireUninterruptibly();
    try {
      return work.get();
    } finally {
      slots.release();
    }
  }
}
