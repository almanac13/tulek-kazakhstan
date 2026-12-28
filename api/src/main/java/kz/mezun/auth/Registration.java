package kz.mezun.auth;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.UuidGenerator;

/** Регистрация, которая ждёт подтверждения email. */
@Entity
@Table(name = "registrations")
class Registration {

  @Id
  @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
  private UUID id;

  private String email;
  private String passwordHash;
  private String fullName;
  private UUID generationId;
  private String className;
  private String consentVersion;
  private byte[] tokenHash;
  private Instant expiresAt;
  private Instant createdAt;

  protected Registration() {}

  Registration(
      String email,
      String passwordHash,
      String fullName,
      UUID generationId,
      String className,
      String consentVersion,
      byte[] tokenHash,
      Instant createdAt,
      Instant expiresAt) {
    this.email = email;
    this.passwordHash = passwordHash;
    this.fullName = fullName;
    this.generationId = generationId;
    this.className = className;
    this.consentVersion = consentVersion;
    this.tokenHash = tokenHash;
    this.createdAt = createdAt;
    this.expiresAt = expiresAt;
  }

  String email() {
    return email;
  }

  String passwordHash() {
    return passwordHash;
  }

  String fullName() {
    return fullName;
  }

  UUID generationId() {
    return generationId;
  }

  String className() {
    return className;
  }

  String consentVersion() {
    return consentVersion;
  }

  Instant createdAt() {
    return createdAt;
  }
}
