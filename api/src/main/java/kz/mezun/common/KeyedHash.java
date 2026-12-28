package kz.mezun.common;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

/** HMAC-SHA-256 с секретом {@code ACCESS_CODE_PEPPER}. Назначение разделяет области применения. */
@Component
public class KeyedHash {

  private final SecretKeySpec key;

  KeyedHash(MezunProperties properties) {
    this.key =
        new SecretKeySpec(
            properties.accessCodePepper().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
  }

  public byte[] hash(String purpose, String value) {
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(key);
      return mac.doFinal((purpose + ":" + value).getBytes(StandardCharsets.UTF_8));
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException(e);
    }
  }
}
