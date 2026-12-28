package kz.mezun.auth;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import kz.mezun.common.PersonalData;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Выгрузка и удаление всего, что известно о человеке. Разделы дают сами модули. */
@Service
class Account {

  private final List<PersonalData> sources;
  private final UserRepository users;
  private final RegistrationRepository registrations;
  private final Consents consents;
  private final JdbcClient db;
  private final ApplicationEventPublisher events;

  Account(
      List<PersonalData> sources,
      UserRepository users,
      RegistrationRepository registrations,
      Consents consents,
      JdbcClient db,
      ApplicationEventPublisher events) {
    this.sources = sources;
    this.users = users;
    this.registrations = registrations;
    this.consents = consents;
    this.db = db;
    this.events = events;
  }

  Map<String, Object> export(UUID userId) {
    var result = new LinkedHashMap<String, Object>();
    result.put("email", users.findById(userId).orElseThrow().email());
    result.put("consents", consents.export(userId));
    sources.forEach(source -> result.put(source.section(), source.export(userId)));
    return result;
  }

  /**
   * Удаляет данные из всех модулей. В журнале остаётся только id, который больше ни на кого не
   * указывает.
   */
  @Transactional
  void delete(UUID userId) {
    String email = users.findById(userId).orElseThrow().email();
    sources.forEach(source -> source.delete(userId));
    consents.delete(userId);
    db.sql("delete from password_resets where user_id = ?").param(userId).update();
    db.sql("delete from role_invitations where lower(email) = lower(?)").param(email).update();
    registrations.deleteByEmail(email);
    users.deleteById(userId);
    events.publishEvent(new UserSessions.AccountDeleted(userId));
  }
}
