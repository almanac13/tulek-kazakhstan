package kz.mezun.organization;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface AccessCodeRepository extends JpaRepository<AccessCode, UUID> {

  @Query(
      """
      select c from AccessCode c
      where c.codeHash = :hash and c.revokedAt is null and c.expiresAt > :now
      """)
  Optional<AccessCode> findUsable(byte[] hash, Instant now);

  @Query("select c from AccessCode c where c.schoolId in :schools and c.revokedAt is null")
  List<AccessCode> findCurrent(Collection<UUID> schools);

  @Modifying
  @Query(
      "update AccessCode c set c.revokedAt = :now where c.schoolId = :school and c.revokedAt is null")
  void revokeCurrent(UUID school, Instant now);
}
