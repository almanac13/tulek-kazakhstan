package kz.mezun.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

class LimitedPasswordEncoderTest {

  /** Считает, сколько паролей проверяется одновременно. */
  private static class Counting implements PasswordEncoder {

    private final AtomicInteger running = new AtomicInteger();
    private final AtomicInteger most = new AtomicInteger();

    @Override
    public String encode(CharSequence rawPassword) {
      matches(rawPassword, "");
      return "hash";
    }

    @Override
    public boolean matches(CharSequence rawPassword, String encodedPassword) {
      most.accumulateAndGet(running.incrementAndGet(), Math::max);
      try {
        Thread.sleep(5);
      } catch (InterruptedException e) {
        throw new IllegalStateException(e);
      } finally {
        running.decrementAndGet();
      }
      return true;
    }
  }

  @Test
  void onlyAFewPasswordsAreHashedAtOnce() {
    var counting = new Counting();
    var encoder = new LimitedPasswordEncoder(counting, 3);
    try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
      for (int i = 0; i < 50; i++) {
        pool.submit(() -> encoder.matches("a", "b"));
        pool.submit(() -> encoder.encode("a"));
      }
    }
    assertThat(counting.most).hasValue(3);
  }
}
