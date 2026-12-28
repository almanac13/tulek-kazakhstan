package kz.mezun.auth;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.UuidGenerator;

@Entity
@Table(name = "users")
class User {

  @Id
  @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
  private UUID id;

  private String email;
  private String passwordHash;
  private Instant emailVerifiedAt;

  protected User() {}

  User(String email, String passwordHash, Instant emailVerifiedAt) {
    this.email = email;
    this.passwordHash = passwordHash;
    this.emailVerifiedAt = emailVerifiedAt;
  }

  UUID id() {
    return id;
  }

  String email() {
    return email;
  }

  String passwordHash() {
    return passwordHash;
  }

  void changePassword(String newHash) {
    this.passwordHash = newHash;
  }
}
