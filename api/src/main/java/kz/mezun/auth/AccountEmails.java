package kz.mezun.auth;

import java.util.UUID;
import kz.mezun.profile.EmailDirectory;
import org.springframework.stereotype.Component;

@Component
class AccountEmails implements EmailDirectory {

  private final UserRepository users;

  AccountEmails(UserRepository users) {
    this.users = users;
  }

  @Override
  public String emailOf(UUID userId) {
    return users.findById(userId).orElseThrow().email();
  }
}
