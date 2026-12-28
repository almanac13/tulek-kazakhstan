package kz.mezun.profile;

import java.util.UUID;

/** Email аккаунта. Реализует модуль auth, чтобы модули не зависели друг от друга. */
public interface EmailDirectory {

  String emailOf(UUID userId);
}
