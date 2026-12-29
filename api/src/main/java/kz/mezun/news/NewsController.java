package kz.mezun.news;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import kz.mezun.common.ApiException;
import kz.mezun.common.PageResponse;
import kz.mezun.membership.ScopeType;
import kz.mezun.membership.Scopes;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Опубликованные новости своего лицея и организации. */
@RestController
@RequestMapping("/api/v1/news")
class NewsController {

  private static final int EXCERPT = 300;

  record NewsSummary(
      UUID id,
      ScopeType scopeType,
      String scopeName,
      String title,
      String excerpt,
      Instant publishedAt) {}

  record NewsArticle(
      UUID id,
      ScopeType scopeType,
      String scopeName,
      String title,
      String body,
      Instant publishedAt) {}

  private final NewsStore store;
  private final Scopes scopes;

  NewsController(NewsStore store, Scopes scopes) {
    this.store = store;
    this.scopes = scopes;
  }

  @GetMapping
  PageResponse<NewsSummary> list(
      @RequestParam(defaultValue = "0") @Min(0) @Max(10_000) int page,
      @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
    Set<UUID> readable = scopes.readable();
    return new PageResponse<>(
        store.published(readable, page, size).stream()
            .map(n ->
                new NewsSummary(
                    n.id(),
                    n.scopeType(),
                    scopes.name(n.scopeType(), n.scopeId()),
                    n.title(),
                    excerpt(n.body()),
                    n.publishedAt()))
            .toList(),
        page,
        size,
        store.countPublished(readable));
  }

  @GetMapping("/{id}")
  NewsArticle get(@PathVariable UUID id) {
    News n = store.findPublished(id, scopes.readable()).orElseThrow(ApiException::notFound);
    return new NewsArticle(
        n.id(),
        n.scopeType(),
        scopes.name(n.scopeType(), n.scopeId()),
        n.title(),
        n.body(),
        n.publishedAt());
  }

  private static String excerpt(String body) {
    return body.codePointCount(0, body.length()) <= EXCERPT
        ? body
        : body.substring(0, body.offsetByCodePoints(0, EXCERPT)).strip() + "…";
  }
}
