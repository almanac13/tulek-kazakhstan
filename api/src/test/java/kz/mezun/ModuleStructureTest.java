package kz.mezun;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

class ModuleStructureTest {

  private final ApplicationModules modules = ApplicationModules.of(MezunApplication.class);

  @Test
  void containsExactlyTheAgreedModules() {
    assertThat(modules.stream().map(module -> module.getIdentifier().toString()))
        .containsExactlyInAnyOrder(
            "auth",
            "organization",
            "membership",
            "profile",
            "news",
            "event",
            "achievement",
            "fund",
            "file",
            "moderation",
            "audit",
            "common");
  }

  @Test
  void modulesRespectEachOthersBoundaries() {
    modules.verify();
  }
}
