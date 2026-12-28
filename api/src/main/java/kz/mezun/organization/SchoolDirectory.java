package kz.mezun.organization;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Лицеи и выпуски. Права проверяет вызывающий модуль. */
@Service
public class SchoolDirectory {

  private final SchoolRepository schools;
  private final GenerationRepository generations;
  private final JdbcClient db;

  SchoolDirectory(SchoolRepository schools, GenerationRepository generations, JdbcClient db) {
    this.schools = schools;
    this.generations = generations;
    this.db = db;
  }

  public Optional<SchoolInfo> school(UUID id) {
    return schools.findById(id).map(School::info);
  }

  public List<SchoolInfo> schools(Collection<UUID> schoolIds, Collection<UUID> organizationIds) {
    return schools.findManaged(schoolIds, organizationIds).stream().map(School::info).toList();
  }

  public Optional<String> organizationName(UUID id) {
    return db.sql("select name from organizations where id = ?")
        .param(id)
        .query(String.class)
        .optional();
  }

  /** Выпуски лицеев, сначала новые. */
  public List<GenerationInfo> generationsOf(Collection<UUID> schoolIds) {
    return generations.findBySchools(schoolIds).stream().map(Generation::info).toList();
  }

  public List<Integer> graduationYears(UUID schoolId) {
    return generations.findYears(schoolId);
  }

  public Optional<GenerationInfo> generation(UUID id) {
    return Optional.ofNullable(generations(List.of(id)).get(id));
  }

  public Map<UUID, GenerationInfo> generations(Collection<UUID> ids) {
    return generations.findWithSchool(ids).stream()
        .map(Generation::info)
        .collect(Collectors.toMap(GenerationInfo::id, Function.identity()));
  }

  public Optional<GenerationInfo> generation(UUID schoolId, int graduationYear) {
    return generations.findBySchoolAndYear(schoolId, graduationYear).map(Generation::info);
  }

  /** Выпуски, которые входят хотя бы в одну из областей. */
  public List<UUID> generationIdsWithin(
      Collection<UUID> generationIds,
      Collection<UUID> schoolIds,
      Collection<UUID> organizationIds) {
    return generations.findIdsWithin(generationIds, schoolIds, organizationIds);
  }

  /**
   * Следующий MEZUN ID выпуска. Строка выпуска остаётся заблокированной до конца транзакции,
   * поэтому одновременные подтверждения получают разные номера, а откат не оставляет пропуска.
   */
  @Transactional(propagation = Propagation.MANDATORY)
  public String nextMezunId(GenerationInfo generation) {
    int number =
        db.sql(
                """
                update generations set last_mezun_number = last_mezun_number + 1
                where id = ? returning last_mezun_number
                """)
            .param(generation.id())
            .query(Integer.class)
            .single();
    return "%s-%d-%04d"
        .formatted(generation.school().prefix(), generation.graduationYear(), number);
  }
}
