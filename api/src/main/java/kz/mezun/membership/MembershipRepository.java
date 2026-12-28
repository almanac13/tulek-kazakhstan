package kz.mezun.membership;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

interface MembershipRepository extends JpaRepository<Membership, UUID> {

  Optional<Membership> findByUserId(UUID userId);

  List<Membership> findByUserIdIn(Collection<UUID> userIds);

  Page<Membership> findByStatusAndGenerationIdIn(
      MembershipStatus status, Collection<UUID> generationIds, Pageable page);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select m from Membership m where m.id = :id")
  Optional<Membership> lock(UUID id);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select m from Membership m where m.userId = :userId")
  Optional<Membership> lockByUser(UUID userId);
}
