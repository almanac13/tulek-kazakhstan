package kz.mezun.auth;

import java.util.UUID;
import kz.mezun.membership.RolesChanged;
import kz.mezun.membership.UserBlocked;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/** Завершение всех сессий пользователя. */
@Component
class UserSessions {

  record PasswordChanged(UUID userId) {}

  record AccountDeleted(UUID userId) {}

  private final FindByIndexNameSessionRepository<? extends Session> sessions;

  UserSessions(FindByIndexNameSessionRepository<? extends Session> sessions) {
    this.sessions = sessions;
  }

  @TransactionalEventListener
  void on(UserBlocked event) {
    endAll(event.userId());
  }

  @TransactionalEventListener
  void on(PasswordChanged event) {
    endAll(event.userId());
  }

  @TransactionalEventListener
  void on(RolesChanged event) {
    endAll(event.userId());
  }

  @TransactionalEventListener
  void on(AccountDeleted event) {
    endAll(event.userId());
  }

  private void endAll(UUID userId) {
    sessions.findByPrincipalName(userId.toString()).keySet().forEach(sessions::deleteById);
  }
}
