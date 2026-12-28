package kz.mezun.common;

import java.util.UUID;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.context.SecurityContextHolder;

/** Кто вошёл. Имя в Authentication хранит id пользователя. Права здесь не проверяются. */
public final class CurrentUser {

  private CurrentUser() {}

  public static boolean isPresent() {
    var authentication = SecurityContextHolder.getContext().getAuthentication();
    return authentication != null
        && authentication.isAuthenticated()
        && !(authentication instanceof AnonymousAuthenticationToken);
  }

  public static UUID id() {
    if (!isPresent()) {
      throw new AuthenticationCredentialsNotFoundException("Not signed in");
    }
    return UUID.fromString(SecurityContextHolder.getContext().getAuthentication().getName());
  }
}
