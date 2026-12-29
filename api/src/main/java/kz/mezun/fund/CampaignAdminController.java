package kz.mezun.fund;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import kz.mezun.audit.AuditLog;
import kz.mezun.common.ApiException;
import kz.mezun.common.CurrentUser;
import kz.mezun.common.PageResponse;
import kz.mezun.membership.Members;
import kz.mezun.membership.MembershipInfo;
import kz.mezun.membership.ScopeType;
import kz.mezun.membership.Scopes;
import kz.mezun.profile.Profiles;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Проекты и отклики лицеев, которыми управляет SCHOOL_ADMIN или SUPER_ADMIN. */
@RestController
@RequestMapping("/api/v1/admin/campaigns")
class CampaignAdminController {

  /** Верхняя граница сумм: число без потерь проходит через JSON в браузер. */
  private static final long MAX_KZT = 1_000_000_000_000L;

  record ManagedCampaign(
      UUID id,
      ScopeType scopeType,
      String scopeName,
      String title,
      String description,
      long goalKzt,
      long raisedKzt,
      boolean completed,
      @Schema(nullable = true) LocalDate reportedAt,
      int interestedCount) {}

  /** Телефона и email нет: их видно на карте выпускника, если он их открыл. */
  record InterestView(
      UUID userId,
      String fullName,
      @Schema(nullable = true) String schoolName,
      @Schema(nullable = true) Integer graduationYear,
      @Schema(nullable = true) String comment,
      Instant createdAt) {}

  record CreateCampaignRequest(
      @NotNull UUID scopeId,
      @NotBlank @Size(max = 200) String title,
      @NotBlank @Size(max = 5_000) String description,
      @NotNull @Min(1) @Max(MAX_KZT) Long goalKzt,
      @NotNull @Min(0) @Max(MAX_KZT) Long raisedKzt,
      @NotNull Boolean completed,
      @Schema(nullable = true) LocalDate reportedAt) {}

  record UpdateCampaignRequest(
      @NotBlank @Size(max = 200) String title,
      @NotBlank @Size(max = 5_000) String description,
      @NotNull @Min(1) @Max(MAX_KZT) Long goalKzt,
      @NotNull @Min(0) @Max(MAX_KZT) Long raisedKzt,
      @NotNull Boolean completed,
      @Schema(nullable = true) LocalDate reportedAt) {}

  private final CampaignStore store;
  private final Scopes scopes;
  private final Members members;
  private final Profiles profiles;
  private final AuditLog audit;

  CampaignAdminController(
      CampaignStore store, Scopes scopes, Members members, Profiles profiles, AuditLog audit) {
    this.store = store;
    this.scopes = scopes;
    this.members = members;
    this.profiles = profiles;
    this.audit = audit;
  }

  @GetMapping
  PageResponse<ManagedCampaign> list(
      @RequestParam(defaultValue = "0") @Min(0) @Max(10_000) int page,
      @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
    List<UUID> administered = Scopes.ids(scopes.administered());
    return new PageResponse<>(
        store.list(administered, CurrentUser.id(), page, size).stream().map(this::view).toList(),
        page,
        size,
        store.count(administered));
  }

  @GetMapping("/{id}")
  ManagedCampaign get(@PathVariable UUID id) {
    return view(find(id));
  }

  @GetMapping("/{id}/interests")
  PageResponse<InterestView> interests(
      @PathVariable UUID id,
      @RequestParam(defaultValue = "0") @Min(0) @Max(10_000) int page,
      @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
    Campaign campaign = find(id);
    var interests = store.interests(id, page, size);
    List<UUID> ids = interests.stream().map(CampaignStore.Interest::userId).toList();
    Map<UUID, String> names = profiles.namesOf(ids);
    Map<UUID, MembershipInfo> memberships =
        members.of(ids).stream()
            .collect(Collectors.toMap(MembershipInfo::userId, Function.identity()));
    return new PageResponse<>(
        interests.stream()
            .map(i -> {
              MembershipInfo m = memberships.get(i.userId());
              return new InterestView(
                  i.userId(),
                  names.getOrDefault(i.userId(), ""),
                  m == null ? null : m.generation().school().name(),
                  m == null ? null : m.generation().graduationYear(),
                  i.comment(),
                  i.createdAt());
            })
            .toList(),
        page,
        size,
        campaign.interestedCount());
  }

  @PostMapping
  @Transactional
  ManagedCampaign create(@Valid @RequestBody CreateCampaignRequest body) {
    Scopes.Scope scope = Scopes.pick(scopes.administered(), body.scopeId());
    var details =
        details(
            body.title(),
            body.description(),
            body.goalKzt(),
            body.raisedKzt(),
            body.completed(),
            body.reportedAt());
    return recorded(
        AuditLog.Action.CAMPAIGN_CREATED, store.create(scope, CurrentUser.id(), details));
  }

  @PatchMapping("/{id}")
  @Transactional
  ManagedCampaign update(@PathVariable UUID id, @Valid @RequestBody UpdateCampaignRequest body) {
    find(id);
    store.update(
        id,
        details(
            body.title(),
            body.description(),
            body.goalKzt(),
            body.raisedKzt(),
            body.completed(),
            body.reportedAt()));
    return recorded(AuditLog.Action.CAMPAIGN_UPDATED, id);
  }

  private static CampaignStore.Details details(
      String title,
      String description,
      long goal,
      long raised,
      boolean completed,
      LocalDate reportedAt) {
    if (raised > 0 && reportedAt == null) {
      throw ApiException.badRequest("report_date_required");
    }
    if (reportedAt != null && reportedAt.isAfter(LocalDate.now(ZoneId.of("Asia/Almaty")))) {
      throw ApiException.badRequest("report_date_in_future");
    }
    return new CampaignStore.Details(
        title.strip(), description.strip(), goal, raised, completed, reportedAt);
  }

  private Campaign find(UUID id) {
    return store
        .find(id, Scopes.ids(scopes.administered()), CurrentUser.id())
        .orElseThrow(ApiException::notFound);
  }

  private ManagedCampaign recorded(AuditLog.Action action, UUID id) {
    Campaign c = find(id);
    audit.record(CurrentUser.id(), action, "campaign", id, c.scopeType().name(), c.scopeId());
    return view(c);
  }

  private ManagedCampaign view(Campaign c) {
    return new ManagedCampaign(
        c.id(),
        c.scopeType(),
        scopes.name(c.scopeType(), c.scopeId()),
        c.title(),
        c.description(),
        c.goalKzt(),
        c.raisedKzt(),
        c.completed(),
        c.reportedAt(),
        c.interestedCount());
  }
}
