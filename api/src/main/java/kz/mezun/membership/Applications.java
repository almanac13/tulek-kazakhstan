package kz.mezun.membership;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import kz.mezun.audit.AuditLog;
import kz.mezun.common.ApiException;
import kz.mezun.common.PageResponse;
import kz.mezun.organization.GenerationInfo;
import kz.mezun.organization.SchoolDirectory;
import kz.mezun.organization.SchoolInfo;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Заявки: подача, очередь и решение. */
@Service
public class Applications {

  record ApplicationView(
      UUID id,
      UUID userId,
      String fullName,
      String schoolName,
      int graduationYear,
      @Schema(nullable = true) String className,
      MembershipStatus status,
      @Schema(nullable = true) String mezunId,
      Instant submittedAt) {}

  private final MembershipRepository memberships;
  private final AccessService access;
  private final SchoolDirectory directory;
  private final ApplicantNames names;
  private final AuditLog audit;

  Applications(
      MembershipRepository memberships,
      AccessService access,
      SchoolDirectory directory,
      ApplicantNames names,
      AuditLog audit) {
    this.memberships = memberships;
    this.access = access;
    this.directory = directory;
    this.names = names;
    this.audit = audit;
  }

  /** Заявка нового пользователя. Код лицея и email к этому моменту уже проверены. */
  @Transactional
  public void submitFirst(UUID userId, UUID generationId, String className) {
    memberships.save(new Membership(userId, generationId, className));
  }

  /** Повторная заявка после отказа, можно с другим лицеем или годом. */
  @Transactional
  void resubmit(SchoolInfo school, int graduationYear, String className) {
    Membership membership =
        memberships
            .lockByUser(access.current().userId())
            .filter(found -> found.status() == MembershipStatus.rejected)
            .orElseThrow(() -> ApiException.conflict("not_rejected"));
    GenerationInfo generation =
        directory
            .generation(school.id(), graduationYear)
            .orElseThrow(() -> ApiException.badRequest("graduation_year_unknown"));
    membership.submit(generation.id(), className);
  }

  @Transactional(readOnly = true)
  PageResponse<ApplicationView> queue(MembershipStatus status, int page, int size) {
    Access reviewer = access.current();
    if (!reviewer.isReviewer()) {
      throw ApiException.forbidden("not_reviewer");
    }
    var generationIds =
        directory.generationIdsWithin(
            reviewer.scopes(Role.AMBASSADOR),
            reviewer.scopes(Role.SCHOOL_ADMIN),
            reviewer.scopes(Role.SUPER_ADMIN));
    Page<Membership> found =
        memberships.findByStatusAndGenerationIdIn(
            status, generationIds, PageRequest.of(page, size, Sort.by("submittedAt", "id")));
    Map<UUID, String> fullNames = names.namesOf(found.map(Membership::userId).toList());
    Map<UUID, GenerationInfo> generations =
        directory.generations(found.map(Membership::generationId).toSet());
    return new PageResponse<>(
        found
            .map(m ->
                view(m, generations.get(m.generationId()), fullNames.getOrDefault(m.userId(), "")))
            .toList(),
        page,
        size,
        found.getTotalElements());
  }

  @Transactional
  ApplicationView decide(UUID membershipId, boolean approve, String reason) {
    Access reviewer = access.current();
    Membership membership = memberships.lock(membershipId).orElseThrow(ApiException::notFound);
    GenerationInfo generation = directory.generation(membership.generationId()).orElseThrow();
    if (!reviewer.canReview(generation)) {
      throw ApiException.notFound();
    }
    if (membership.userId().equals(reviewer.userId())) {
      throw ApiException.forbidden("own_application");
    }
    if (membership.status() != MembershipStatus.pending) {
      throw ApiException.conflict("already_decided");
    }
    if (approve) {
      membership.approve(reviewer.userId(), directory.nextMezunId(generation));
    } else {
      membership.reject(reviewer.userId(), reason);
    }
    audit.record(
        reviewer.userId(),
        approve ? AuditLog.Action.APPLICATION_APPROVED : AuditLog.Action.APPLICATION_REJECTED,
        "membership",
        membership.id(),
        ScopeType.generation.name(),
        generation.id());
    var fullNames = names.namesOf(List.of(membership.userId()));
    return view(membership, generation, fullNames.getOrDefault(membership.userId(), ""));
  }

  private static ApplicationView view(
      Membership membership, GenerationInfo generation, String fullName) {
    MembershipInfo info = membership.info(generation);
    return new ApplicationView(
        info.id(),
        membership.userId(),
        fullName,
        generation.school().name(),
        generation.graduationYear(),
        info.className(),
        info.status(),
        info.mezunId(),
        membership.submittedAt());
  }
}
