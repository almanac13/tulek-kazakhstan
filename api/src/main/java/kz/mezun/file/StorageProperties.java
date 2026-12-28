package kz.mezun.file;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("mezun.storage")
record StorageProperties(
    String endpoint, String region, String bucket, String accessKey, String secretKey) {

  @Override
  public String toString() {
    return "StorageProperties";
  }
}
