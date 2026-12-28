package kz.mezun.organization;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.UuidGenerator;

@Entity
@Table(name = "access_codes")
class AccessCode {

  @Id
  @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
  private UUID id;

  private UUID schoolId;
  private byte[] codeHash;
  private Instant expiresAt;
  private Instant revokedAt;

  protected AccessCode() {}

  AccessCode(UUID schoolId, byte[] codeHash, Instant expiresAt) {
    this.schoolId = schoolId;
    this.codeHash = codeHash;
    this.expiresAt = expiresAt;
  }

  UUID schoolId() {
    return schoolId;
  }

  Instant expiresAt() {
    return expiresAt;
  }
}
