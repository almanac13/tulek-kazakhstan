package kz.mezun.organization;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "schools")
class School {

  @Id private UUID id;
  private UUID organizationId;
  private String name;
  private String city;
  private String prefix;

  SchoolInfo info() {
    return new SchoolInfo(id, organizationId, name, city, prefix);
  }
}
