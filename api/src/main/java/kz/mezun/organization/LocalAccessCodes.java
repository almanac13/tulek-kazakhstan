package kz.mezun.organization;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Известные коды для профиля local: LOCAL-TLP, LOCAL-SMR, LOCAL-BRS. В SQL их не записать, потому
 * что HMAC зависит от секрета. Код, который уже сменили в админке, не трогает.
 */
@Component
@Profile("local")
class LocalAccessCodes implements ApplicationRunner {

  private final AccessCodes codes;
  private final SchoolRepository schools;

  LocalAccessCodes(AccessCodes codes, SchoolRepository schools) {
    this.codes = codes;
    this.schools = schools;
  }

  @Override
  public void run(ApplicationArguments args) {
    for (School school : schools.findAll()) {
      SchoolInfo info = school.info();
      if (codes.expirations(List.of(info.id())).isEmpty()) {
        codes.replace(info.id(), "LOCAL-" + info.prefix(), Duration.ofDays(3650));
      }
    }
  }
}
