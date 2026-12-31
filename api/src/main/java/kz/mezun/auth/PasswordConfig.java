package kz.mezun.auth;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration(proxyBeanMethods = false)
class PasswordConfig {

  /** Пароль считает процессор, поэтому больше одного на ядро сразу не ускоряет. */
  static final int AT_ONCE = Runtime.getRuntime().availableProcessors();

  /** Argon2id. */
  @Bean
  PasswordEncoder passwordEncoder() {
    return new LimitedPasswordEncoder(
        Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8(), AT_ONCE);
  }
}
