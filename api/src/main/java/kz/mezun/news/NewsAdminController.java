package kz.mezun.news;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import kz.mezun.audit.AuditLog;
import kz.mezun.common.ApiException;
import kz.mezun.common.CurrentUser;
import kz.mezun.common.PageResponse;
import kz.mezun.membership.ScopeType;
import kz.mezun.membership.Scopes;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Новости и черновики лицеев, которыми управляет SCHOOL_ADMIN или SUPER_ADMIN. */
@RestController
@RequestMapping("/api/v1/admin/news")
class NewsAdminController {

  record ManagedNews(
      UUID id,
      ScopeType scopeType,
      String scopeName,
      String title,
      String body,
      NewsStatus status,
      @Schema(nullable = true) Instant publishedAt) {}

  record CreateNewsRequest(
      @NotNull UUID scopeId,
      @NotBlank @Size(max = 200) String title,
      @NotBlank @Size(max = 10_000) String body,
      @NotNull Boolean published) {}

  /** Область после создания не меняется. */
  record UpdateNewsRequest(
      @NotBlank @Size(max = 200) String title,
      @NotBlank @Size(max = 10_000) String body,
      @NotNull Boolean published) {}

  private final NewsStore store;
  private final Scopes scopes;
  private final AuditLog audit;

  NewsAdminController(NewsStore store, Scopes scopes, AuditLog audit) {
    this.store = store;
    this.scopes = scopes;
    this.audit = audit;
  }

  @GetMapping
  PageResponse<ManagedNews> list(
      @RequestParam(defaultValue = "0") @Min(0) @Max(10_000) int page,
      @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
    List<UUID> managed = managedIds();
    return new PageResponse<>(
        store.all(managed, page, size).stream().map(this::view).toList(),
        page,
        size,
        store.countAll(managed));
  }

  @GetMapping("/{id}")
  ManagedNews get(@PathVariable UUID id) {
    return view(find(id));
  }

  @PostMapping
  @Transactional
  ManagedNews create(@Valid @RequestBody CreateNewsRequest body) {
    Scopes.Scope scope = Scopes.pick(scopes.administered(), body.scopeId());
    UUID id =
        store.create(
            scope, CurrentUser.id(), body.title().strip(), body.body().strip(), body.published());
    return recorded(AuditLog.Action.NEWS_CREATED, find(id));
  }

  @PatchMapping("/{id}")
  @Transactional
  ManagedNews update(@PathVariable UUID id, @Valid @RequestBody UpdateNewsRequest body) {
    find(id);
    store.update(id, body.title().strip(), body.body().strip(), body.published());
    return recorded(AuditLog.Action.NEWS_UPDATED, find(id));
  }

  private News find(UUID id) {
    return store.find(id, managedIds()).orElseThrow(ApiException::notFound);
  }

  private List<UUID> managedIds() {
    return Scopes.ids(scopes.administered());
  }

  private ManagedNews recorded(AuditLog.Action action, News n) {
    audit.record(CurrentUser.id(), action, "news", n.id(), n.scopeType().name(), n.scopeId());
    return view(n);
  }

  private ManagedNews view(News n) {
    return new ManagedNews(
        n.id(),
        n.scopeType(),
        scopes.name(n.scopeType(), n.scopeId()),
        n.title(),
        n.body(),
        n.status(),
        n.publishedAt());
  }
}
