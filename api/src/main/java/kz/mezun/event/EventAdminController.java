package kz.mezun.event;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Set;
import java.util.UUID;
import kz.mezun.common.CurrentUser;
import kz.mezun.common.PageResponse;
import kz.mezun.membership.ScopeType;
import kz.mezun.membership.Scopes;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Ивенты областей, которыми управляет AMBASSADOR, SCHOOL_ADMIN или SUPER_ADMIN. */
@RestController
@RequestMapping("/api/v1/admin/events")
class EventAdminController {

  /** {@code startsAtLocal}: то же время по Казахстану, для поля формы. */
  record ManagedEvent(
      UUID id,
      ScopeType scopeType,
      String scopeName,
      String title,
      String description,
      Instant startsAt,
      LocalDateTime startsAtLocal,
      String place,
      @Schema(nullable = true) Integer capacity,
      int goingCount,
      boolean started,
      boolean cancelled) {}

  record CreateEventRequest(
      @NotNull UUID scopeId,
      @NotBlank @Size(max = 200) String title,
      @NotBlank @Size(max = 5_000) String description,
      @NotNull LocalDateTime startsAtLocal,
      @NotBlank @Size(max = 200) String place,
      @Schema(nullable = true) @Min(1) @Max(100_000) Integer capacity) {}

  /** Область после создания не меняется: на ивент уже могли отметиться. */
  record UpdateEventRequest(
      @NotBlank @Size(max = 200) String title,
      @NotBlank @Size(max = 5_000) String description,
      @NotNull LocalDateTime startsAtLocal,
      @NotBlank @Size(max = 200) String place,
      @Schema(nullable = true) @Min(1) @Max(100_000) Integer capacity) {}

  private final Events events;
  private final EventStore store;
  private final Scopes scopes;

  EventAdminController(Events events, EventStore store, Scopes scopes) {
    this.events = events;
    this.store = store;
    this.scopes = scopes;
  }

  @GetMapping
  PageResponse<ManagedEvent> list(
      @RequestParam(defaultValue = "upcoming") EventStore.Period period,
      @RequestParam(defaultValue = "0") @Min(0) @Max(10_000) int page,
      @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
    Set<UUID> managed = events.managedIds();
    var filter = new EventStore.Filter(null, period, false);
    UUID viewer = CurrentUser.id();
    return new PageResponse<>(
        store.search(managed, viewer, filter, page, size).stream().map(this::view).toList(),
        page,
        size,
        store.count(managed, viewer, filter));
  }

  @GetMapping("/{id}")
  ManagedEvent get(@PathVariable UUID id) {
    return view(events.managed(id));
  }

  @PostMapping
  ManagedEvent create(@Valid @RequestBody CreateEventRequest body) {
    return view(
        events.create(
            body.scopeId(),
            details(
                body.title(),
                body.description(),
                body.startsAtLocal(),
                body.place(),
                body.capacity())));
  }

  @PatchMapping("/{id}")
  ManagedEvent update(@PathVariable UUID id, @Valid @RequestBody UpdateEventRequest body) {
    return view(
        events.update(
            id,
            details(
                body.title(),
                body.description(),
                body.startsAtLocal(),
                body.place(),
                body.capacity())));
  }

  /** Отменённый ивент остаётся в списке с пометкой. Вернуть его нельзя. */
  @PostMapping("/{id}/cancel")
  ManagedEvent cancel(@PathVariable UUID id) {
    return view(events.cancel(id));
  }

  private static EventStore.Details details(
      String title, String description, LocalDateTime startsAt, String place, Integer capacity) {
    return new EventStore.Details(
        title.strip(), description.strip(), Events.instant(startsAt), place.strip(), capacity);
  }

  private ManagedEvent view(Event e) {
    return new ManagedEvent(
        e.id(),
        e.scopeType(),
        scopes.name(e.scopeType(), e.scopeId()),
        e.title(),
        e.description(),
        e.startsAt(),
        LocalDateTime.ofInstant(e.startsAt(), Events.KAZAKHSTAN),
        e.place(),
        e.capacity(),
        e.goingCount(),
        e.hasStarted(),
        e.cancelled());
  }
}
