package kz.mezun.auth;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface RegistrationRepository extends JpaRepository<Registration, UUID> {

  Optional<Registration> findByTokenHashAndExpiresAtAfter(byte[] tokenHash, Instant now);

  @Modifying
  @Query("delete from Registration r where lower(r.email) = lower(:email)")
  void deleteByEmail(String email);

  @Modifying
  @Query("delete from Registration r where r.expiresAt < :now")
  void deleteExpired(Instant now);
}
