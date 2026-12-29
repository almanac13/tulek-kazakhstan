package kz.mezun.event;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import kz.mezun.common.CurrentUser;
import kz.mezun.common.PageResponse;
import kz.mezun.membership.ScopeType;
import kz.mezun.membership.Scopes;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Ивенты своего выпуска, лицея и организации. */
@RestController
@RequestMapping("/api/v1/events")
class EventController {

  record EventView(
      UUID id,
      ScopeType scopeType,
      String scopeName,
      String title,
      String description,
      Instant startsAt,
      String place,
      @Schema(nullable = true) Integer capacity,
      int goingCount,
      boolean going,
      boolean started,
      boolean cancelled) {}

  record RsvpRequest(@NotNull Boolean going) {}

  private final Events events;
  private final EventStore store;
  private final Scopes scopes;

  EventController(Events events, EventStore store, Scopes scopes) {
    this.events = events;
    this.store = store;
    this.scopes = scopes;
  }

  @GetMapping
  PageResponse<EventView> list(
      @RequestParam(required = false) ScopeType scope,
      @RequestParam(defaultValue = "upcoming") EventStore.Period period,
      @RequestParam(defaultValue = "false") boolean mine,
      @RequestParam(defaultValue = "0") @Min(0) @Max(10_000) int page,
      @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
    Set<UUID> readable = scopes.readable();
    var filter = new EventStore.Filter(scope, period, mine);
    UUID viewer = CurrentUser.id();
    return new PageResponse<>(
        store.search(readable, viewer, filter, page, size).stream().map(this::view).toList(),
        page,
        size,
        store.count(readable, viewer, filter));
  }

  @GetMapping("/{id}")
  EventView get(@PathVariable UUID id) {
    return view(events.visible(id));
  }

  /** Повторный запрос ничего не меняет. */
  @PutMapping("/{id}/rsvp")
  EventView rsvp(@PathVariable UUID id, @Valid @RequestBody RsvpRequest body) {
    return view(events.rsvp(id, body.going()));
  }

  private EventView view(Event e) {
    return new EventView(
        e.id(),
        e.scopeType(),
        scopes.name(e.scopeType(), e.scopeId()),
        e.title(),
        e.description(),
        e.startsAt(),
        e.place(),
        e.capacity(),
        e.goingCount(),
        e.going(),
        e.hasStarted(),
        e.cancelled());
  }
}
