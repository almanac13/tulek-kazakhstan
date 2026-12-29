package kz.mezun.membership;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import kz.mezun.common.ApiException;
import kz.mezun.organization.GenerationInfo;
import kz.mezun.organization.SchoolDirectory;
import kz.mezun.organization.SchoolInfo;
import org.springframework.stereotype.Service;

/** Области новостей и ивентов: что человек читает и чем управляет. */
@Service
public class Scopes {

  public record Scope(ScopeType type, UUID id, UUID organizationId, String name) {}

  private final AccessService access;
  private final SchoolDirectory directory;

  Scopes(AccessService access, SchoolDirectory directory) {
    this.access = access;
    this.directory = directory;
  }

  /**
   * Области, публикации которых видны: свои выпуск, лицей и организация, а для админов ещё всё, чем
   * они управляют. После отказа и без членства читать нечего.
   */
  public Set<UUID> readable() {
    Access viewer = access.current();
    var ids = new HashSet<UUID>();
    managed().forEach(scope -> Stream.of(scope.id(), scope.organizationId()).forEach(ids::add));
    viewer
        .membership()
        .filter(
            m -> m.status() == MembershipStatus.approved || m.status() == MembershipStatus.pending)
        .map(MembershipInfo::generation)
        .ifPresent(g -> ids.addAll(List.of(g.id(), g.school().id(), g.school().organizationId())));
    if (ids.isEmpty()) {
      throw ApiException.forbidden("not_approved");
    }
    return ids;
  }

  /** Области, где человек создаёт публикации: сначала организация, потом лицеи с выпусками. */
  public List<Scope> managed() {
    Access admin = access.current();
    List<UUID> organizations = admin.scopes(Role.SUPER_ADMIN);
    List<SchoolInfo> schools = directory.schools(admin.scopes(Role.SCHOOL_ADMIN), organizations);
    var result = new ArrayList<Scope>();
    for (UUID id : organizations) {
      result.add(
          new Scope(ScopeType.organization, id, id, directory.organizationName(id).orElse("")));
    }
    for (SchoolInfo school : schools) {
      result.add(new Scope(ScopeType.school, school.id(), school.organizationId(), school.name()));
    }
    Stream.concat(
            directory.generationsOf(schools.stream().map(SchoolInfo::id).toList()).stream(),
            directory.generations(admin.scopes(Role.AMBASSADOR)).values().stream())
        .distinct()
        .map(Scopes::scope)
        .forEach(result::add);
    return result;
  }

  /**
   * Лицеи и организации, которыми управляет SCHOOL_ADMIN или SUPER_ADMIN. У AMBASSADOR таких нет:
   * новости, фонд и модерация ему закрыты.
   */
  public List<Scope> administered() {
    List<Scope> result = managed().stream().filter(s -> s.type() != ScopeType.generation).toList();
    if (result.isEmpty()) {
      throw ApiException.forbidden("not_admin");
    }
    return result;
  }

  public static List<UUID> ids(List<Scope> scopes) {
    return scopes.stream().map(Scope::id).toList();
  }

  /** Область из списка. Чужая для просящего не существует. */
  public static Scope pick(List<Scope> scopes, UUID id) {
    return scopes.stream()
        .filter(scope -> scope.id().equals(id))
        .findFirst()
        .orElseThrow(ApiException::notFound);
  }

  public String name(ScopeType type, UUID id) {
    return switch (type) {
      case organization -> directory.organizationName(id).orElse("");
      case school -> directory.school(id).map(SchoolInfo::name).orElse("");
      case generation -> directory.generation(id).map(g -> scope(g).name()).orElse("");
    };
  }

  private static Scope scope(GenerationInfo generation) {
    SchoolInfo school = generation.school();
    return new Scope(
        ScopeType.generation,
        generation.id(),
        school.organizationId(),
        school.name() + ", " + generation.graduationYear());
  }
}
