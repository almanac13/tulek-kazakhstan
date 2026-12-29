package kz.mezun.fund;

import java.time.LocalDate;
import java.util.UUID;
import kz.mezun.membership.ScopeType;
import org.jspecify.annotations.Nullable;

/** {@code interested} и {@code comment} относятся к тому, кто спрашивает. */
record Campaign(
    UUID id,
    ScopeType scopeType,
    UUID scopeId,
    String title,
    String description,
    long goalKzt,
    long raisedKzt,
    boolean completed,
    @Nullable LocalDate reportedAt,
    int interestedCount,
    boolean interested,
    @Nullable String comment) {}
