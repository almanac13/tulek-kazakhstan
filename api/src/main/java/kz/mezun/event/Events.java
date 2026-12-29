package kz.mezun.event;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import kz.mezun.audit.AuditLog;
import kz.mezun.common.ApiException;
import kz.mezun.common.CurrentUser;
import kz.mezun.membership.AccessService;
import kz.mezun.membership.Scopes;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class Events {

  /** Время ивентов вводят и показывают по Казахстану, в базе и API лежит UTC. */
  static final ZoneId KAZAKHSTAN = ZoneId.of("Asia/Almaty");

  private final EventStore store;
  private final Scopes scopes;
  private final AccessService access;
  private final AuditLog audit;

  Events(EventStore store, Scopes scopes, AccessService access, AuditLog audit) {
    this.store = store;
    this.scopes = scopes;
    this.access = access;
    this.audit = audit;
  }

  Event visible(UUID id) {
    return store.find(id, scopes.readable(), CurrentUser.id()).orElseThrow(ApiException::notFound);
  }

  @Transactional
  Event rsvp(UUID id, boolean going) {
    Set<UUID> readable = scopes.readable();
    UUID user = CurrentUser.id();
    store.lock(id);
    Event event = store.find(id, readable, user).orElseThrow(ApiException::notFound);
    if (!access.current().isApproved()) {
      throw ApiException.forbidden("not_approved");
    }
    requireOpen(event);
    if (event.going() != going) {
      if (going && event.capacity() != null && event.goingCount() >= event.capacity()) {
        throw ApiException.conflict("event_full");
      }
      store.setGoing(id, user, going);
    }
    return visible(id);
  }

  List<Scopes.Scope> managed() {
    List<Scopes.Scope> managed = scopes.managed();
    if (managed.isEmpty()) {
      throw ApiException.forbidden("not_admin");
    }
    return managed;
  }

  Set<UUID> managedIds() {
    return managed().stream().map(Scopes.Scope::id).collect(Collectors.toUnmodifiableSet());
  }

  Event managed(UUID id) {
    return store.find(id, managedIds(), CurrentUser.id()).orElseThrow(ApiException::notFound);
  }

  @Transactional
  Event create(UUID scopeId, EventStore.Details details) {
    Scopes.Scope scope = Scopes.pick(managed(), scopeId);
    requireFuture(details);
    return recorded(AuditLog.Action.EVENT_CREATED, store.create(scope, CurrentUser.id(), details));
  }

  @Transactional
  Event update(UUID id, EventStore.Details details) {
    store.lock(id);
    Event event = managed(id);
    requireOpen(event);
    requireFuture(details);
    if (details.capacity() != null && details.capacity() < event.goingCount()) {
      throw ApiException.conflict("capacity_below_going");
    }
    store.update(id, details);
    return recorded(AuditLog.Action.EVENT_UPDATED, id);
  }

  @Transactional
  Event cancel(UUID id) {
    store.lock(id);
    requireOpen(managed(id));
    store.cancel(id);
    return recorded(AuditLog.Action.EVENT_CANCELLED, id);
  }

  private Event recorded(AuditLog.Action action, UUID id) {
    Event event = managed(id);
    audit.record(CurrentUser.id(), action, "event", id, event.scopeType().name(), event.scopeId());
    return event;
  }

  static Instant instant(LocalDateTime local) {
    return local.atZone(KAZAKHSTAN).toInstant();
  }

  private static void requireOpen(Event event) {
    if (event.cancelled()) {
      throw ApiException.conflict("event_cancelled");
    }
    if (event.hasStarted()) {
      throw ApiException.conflict("event_started");
    }
  }

  private static void requireFuture(EventStore.Details details) {
    if (!details.startsAt().isAfter(Instant.now())) {
      throw ApiException.badRequest("event_in_past");
    }
  }
}
