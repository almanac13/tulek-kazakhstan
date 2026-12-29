package kz.mezun.news;

import java.time.Instant;
import java.util.UUID;
import kz.mezun.membership.ScopeType;
import org.jspecify.annotations.Nullable;

record News(
    UUID id,
    ScopeType scopeType,
    UUID scopeId,
    String title,
    String body,
    NewsStatus status,
    @Nullable Instant publishedAt) {}
