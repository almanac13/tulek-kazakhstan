package kz.mezun.event;

import java.time.Instant;
import java.util.UUID;
import kz.mezun.membership.ScopeType;
import org.jspecify.annotations.Nullable;

/** {@code goingCount}: сколько человек идёт. {@code going}: идёт ли тот, кто спрашивает. */
record Event(
    UUID id,
    ScopeType scopeType,
    UUID scopeId,
    String title,
    String description,
    Instant startsAt,
    String place,
    @Nullable Integer capacity,
    boolean cancelled,
    int goingCount,
    boolean going) {

  boolean hasStarted() {
    return !startsAt.isAfter(Instant.now());
  }
}
