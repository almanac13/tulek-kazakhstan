package kz.mezun.organization;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

interface SchoolRepository extends JpaRepository<School, UUID> {

  @Query(
      """
      select s from School s
      where s.id in :schools or s.organizationId in :organizations
      order by s.name, s.id
      """)
  List<School> findManaged(Collection<UUID> schools, Collection<UUID> organizations);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select s from School s where s.id = :id")
  Optional<School> lock(UUID id);
}
