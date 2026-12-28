package kz.mezun.organization;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface GenerationRepository extends JpaRepository<Generation, UUID> {

  @Query(
      """
      select g from Generation g join fetch g.school s
      where s.id in :schoolIds order by g.graduationYear desc
      """)
  List<Generation> findBySchools(Collection<UUID> schoolIds);

  @Query("select g from Generation g join fetch g.school where g.id in :ids")
  List<Generation> findWithSchool(Collection<UUID> ids);

  @Query(
      """
      select g from Generation g join fetch g.school s
      where s.id = :schoolId and g.graduationYear = :year
      """)
  Optional<Generation> findBySchoolAndYear(UUID schoolId, int year);

  @Query(
      """
      select g.graduationYear from Generation g
      where g.school.id = :schoolId order by g.graduationYear desc
      """)
  List<Integer> findYears(UUID schoolId);

  @Query(
      """
      select g.id from Generation g join g.school s
      where g.id in :generations or s.id in :schools or s.organizationId in :organizations
      """)
  List<UUID> findIdsWithin(
      Collection<UUID> generations, Collection<UUID> schools, Collection<UUID> organizations);
}
