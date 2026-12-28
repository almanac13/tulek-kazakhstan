package kz.mezun.organization;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import kz.mezun.common.ApiException;
import kz.mezun.common.KeyedHash;
import kz.mezun.common.RateLimiter;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Коды лицеев. Код открывает только заявку, доступа не даёт. */
@Service
public class AccessCodes {

  /** Новый код. Показывается один раз, в базе остаётся только HMAC. */
  public record NewCode(String code, Instant expiresAt) {

    @Override
    public String toString() {
      return "NewCode[expiresAt=" + expiresAt + "]";
    }
  }

  private static final int WRONG_CODES_LIMIT = 5;
  private static final Duration WRONG_CODES_WINDOW = Duration.ofMinutes(15);

  /** Без похожих знаков: I, L, O, U. 12 знаков дают 60 бит. */
  private static final String ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ";

  private final AccessCodeRepository codes;
  private final SchoolRepository schools;
  private final KeyedHash hash;
  private final RateLimiter limiter;
  private final SecureRandom random = new SecureRandom();

  AccessCodes(
      AccessCodeRepository codes, SchoolRepository schools, KeyedHash hash, RateLimiter limiter) {
    this.codes = codes;
    this.schools = schools;
    this.hash = hash;
    this.limiter = limiter;
  }

  /**
   * Лицей по коду. Неверный, просроченный и отозванный коды отвечают одинаково. Шестая попытка
   * после пяти неверных отклоняется, даже если код верный. Не вызывайте внутри транзакции.
   */
  public SchoolInfo verify(String code, String clientAddress) {
    UUID attempt =
        limiter.acquire("access-code", clientAddress, WRONG_CODES_LIMIT, WRONG_CODES_WINDOW);
    SchoolInfo school =
        codes
            .findUsable(hashOf(code), Instant.now())
            .flatMap(found -> schools.findById(found.schoolId()))
            .map(School::info)
            .orElseThrow(() -> ApiException.badRequest("access_code_invalid"));
    limiter.release(attempt);
    return school;
  }

  /** Выдаёт новый код и сразу отключает старый. */
  @Transactional
  public NewCode rotate(UUID schoolId, Duration lifetime) {
    StringBuilder code = new StringBuilder();
    for (int i = 0; i < 12; i++) {
      if (i > 0 && i % 4 == 0) {
        code.append('-');
      }
      code.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
    }
    return replace(schoolId, code.toString(), lifetime);
  }

  @Transactional
  NewCode replace(UUID schoolId, String code, Duration lifetime) {
    schools.lock(schoolId).orElseThrow(ApiException::notFound);
    Instant now = Instant.now();
    codes.revokeCurrent(schoolId, now);
    AccessCode saved = codes.save(new AccessCode(schoolId, hashOf(code), now.plus(lifetime)));
    return new NewCode(code, saved.expiresAt());
  }

  /** Срок действующих кодов по лицеям. Просроченный, но не отозванный код тоже попадает сюда. */
  public Map<UUID, Instant> expirations(Collection<UUID> schoolIds) {
    return codes.findCurrent(schoolIds).stream()
        .collect(Collectors.toMap(AccessCode::schoolId, AccessCode::expiresAt));
  }

  private byte[] hashOf(String code) {
    String normalized =
        code.toUpperCase(Locale.ROOT)
            .replaceAll("[^0-9A-Z]", "")
            .replace('O', '0')
            .replace('I', '1')
            .replace('L', '1');
    return hash.hash("access-code", normalized);
  }
}
