package kz.mezun.membership;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import kz.mezun.audit.AuditLog;
import kz.mezun.common.ApiException;
import kz.mezun.organization.AccessCodes;
import kz.mezun.organization.SchoolDirectory;
import kz.mezun.organization.SchoolInfo;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Лицеи, которыми управляет админ, и смена их кодов. */
@Service
class ManagedSchools {

  record ManagedSchool(
      UUID id, String name, String city, @Schema(nullable = true) Instant codeExpiresAt) {}

  private final AccessService access;
  private final SchoolDirectory directory;
  private final AccessCodes codes;
  private final AuditLog audit;

  ManagedSchools(
      AccessService access, SchoolDirectory directory, AccessCodes codes, AuditLog audit) {
    this.access = access;
    this.directory = directory;
    this.codes = codes;
    this.audit = audit;
  }

  List<ManagedSchool> list() {
    Access admin = access.current();
    List<SchoolInfo> schools =
        directory.schools(admin.scopes(Role.SCHOOL_ADMIN), admin.scopes(Role.SUPER_ADMIN));
    Map<UUID, Instant> expirations =
        codes.expirations(schools.stream().map(SchoolInfo::id).toList());
    return schools.stream()
        .map(s -> new ManagedSchool(s.id(), s.name(), s.city(), expirations.get(s.id())))
        .toList();
  }

  @Transactional
  AccessCodes.NewCode rotateCode(UUID schoolId, Duration lifetime) {
    Access admin = access.current();
    directory.school(schoolId).filter(admin::canAdminister).orElseThrow(ApiException::notFound);
    AccessCodes.NewCode code = codes.rotate(schoolId, lifetime);
    audit.record(
        admin.userId(),
        AuditLog.Action.ACCESS_CODE_ROTATED,
        "school",
        schoolId,
        ScopeType.school.name(),
        schoolId);
    return code;
  }
}
