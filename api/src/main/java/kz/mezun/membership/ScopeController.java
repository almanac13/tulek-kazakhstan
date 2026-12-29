package kz.mezun.membership;

import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Области, из которых админ выбирает при создании новости или ивента. */
@RestController
class ScopeController {

  record ManagedScope(ScopeType type, UUID id, String name) {}

  private final Scopes scopes;

  ScopeController(Scopes scopes) {
    this.scopes = scopes;
  }

  @GetMapping("/api/v1/admin/scopes")
  List<ManagedScope> list() {
    return scopes.managed().stream()
        .map(s -> new ManagedScope(s.type(), s.id(), s.name()))
        .toList();
  }
}
