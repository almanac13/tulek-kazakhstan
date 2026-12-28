package kz.mezun.common;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("mezun")
public record MezunProperties(
    String accessCodePepper, String webBaseUrl, String mailFrom, String consentVersion) {

  public MezunProperties {
    if (accessCodePepper == null || accessCodePepper.length() < 32) {
      throw new IllegalArgumentException("ACCESS_CODE_PEPPER must have at least 32 characters");
    }
  }

  /** Без значений: в логах секрета быть не должно. */
  @Override
  public String toString() {
    return "MezunProperties";
  }
}
