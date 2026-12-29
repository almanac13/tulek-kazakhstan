package kz.mezun.fund;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;
import kz.mezun.common.ApiException;
import kz.mezun.common.CurrentUser;
import kz.mezun.common.PageResponse;
import kz.mezun.common.Text;
import kz.mezun.membership.Access;
import kz.mezun.membership.AccessService;
import kz.mezun.membership.ScopeType;
import kz.mezun.membership.Scopes;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Проекты фонда. Отклик «Хочу помочь» это не платёж: денег платформа не принимает. */
@RestController
@RequestMapping("/api/v1/campaigns")
class CampaignController {

  record CampaignView(
      UUID id,
      ScopeType scopeType,
      String scopeName,
      String title,
      String description,
      long goalKzt,
      long raisedKzt,
      boolean completed,
      @Schema(nullable = true) LocalDate reportedAt,
      int interestedCount,
      boolean interested,
      @Schema(nullable = true) String comment) {}

  /** {@code interested = false} отменяет отклик. */
  record InterestRequest(
      @NotNull Boolean interested, @Schema(nullable = true) @Size(max = 500) String comment) {}

  private final CampaignStore store;
  private final Scopes scopes;
  private final AccessService access;

  CampaignController(CampaignStore store, Scopes scopes, AccessService access) {
    this.store = store;
    this.scopes = scopes;
    this.access = access;
  }

  @GetMapping
  PageResponse<CampaignView> list(
      @RequestParam(defaultValue = "0") @Min(0) @Max(10_000) int page,
      @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
    Set<UUID> readable = readable();
    return new PageResponse<>(
        store.list(readable, CurrentUser.id(), page, size).stream().map(this::view).toList(),
        page,
        size,
        store.count(readable));
  }

  @GetMapping("/{id}")
  CampaignView get(@PathVariable UUID id) {
    return view(find(id));
  }

  @PutMapping("/{id}/interest")
  CampaignView interest(@PathVariable UUID id, @Valid @RequestBody InterestRequest body) {
    Campaign campaign = find(id);
    Access person = access.current();
    if (!person.isApproved()) {
      throw ApiException.forbidden("not_approved");
    }
    if (!body.interested()) {
      store.removeInterest(id, person.userId());
    } else if (campaign.completed()) {
      throw ApiException.conflict("campaign_completed");
    } else {
      store.saveInterest(id, person.userId(), Text.clean(body.comment()));
    }
    return view(find(id));
  }

  private Campaign find(UUID id) {
    return store.find(id, readable(), CurrentUser.id()).orElseThrow(ApiException::notFound);
  }

  /** Фонд открыт подтверждённым и админам, но не pending. */
  private Set<UUID> readable() {
    Access viewer = access.current();
    if (!viewer.isApproved() && viewer.roles().isEmpty()) {
      throw ApiException.forbidden("not_approved");
    }
    return scopes.readable();
  }

  private CampaignView view(Campaign c) {
    return new CampaignView(
        c.id(),
        c.scopeType(),
        scopes.name(c.scopeType(), c.scopeId()),
        c.title(),
        c.description(),
        c.goalKzt(),
        c.raisedKzt(),
        c.completed(),
        c.reportedAt(),
        c.interestedCount(),
        c.interested(),
        c.comment());
  }
}
