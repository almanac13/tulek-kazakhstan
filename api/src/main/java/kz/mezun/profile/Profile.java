package kz.mezun.profile;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

/** Пока только имя. Остальные поля и приватность появятся на этапе 3. */
@Entity
@Table(name = "profiles")
class Profile {

  @Id private UUID userId;
  private String fullName;

  protected Profile() {}

  Profile(UUID userId, String fullName) {
    this.userId = userId;
    this.fullName = fullName;
  }

  UUID userId() {
    return userId;
  }

  String fullName() {
    return fullName;
  }
}
