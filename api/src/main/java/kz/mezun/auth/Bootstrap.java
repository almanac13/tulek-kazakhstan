package kz.mezun.auth;

import java.util.UUID;
import kz.mezun.membership.Role;
import kz.mezun.membership.RoleGrant;
import kz.mezun.membership.Roles;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Первый запуск на пустом сервере: создаёт организацию и отправляет приглашение первому SUPER_ADMIN
 * на адрес из {@code BOOTSTRAP_SUPER_ADMIN_EMAIL}. Пароль нигде не задаётся, человек придумывает
 * его сам по ссылке. Если в организации уже есть SUPER_ADMIN или приглашение ещё действует, ничего
 * не делает.
 */
@Component
@EnableConfigurationProperties(BootstrapProperties.class)
class Bootstrap implements ApplicationRunner {

  private static final Logger log = LoggerFactory.getLogger(Bootstrap.class);
  private static final long LOCK = 7_301_001;

  private final BootstrapProperties properties;
  private final JdbcClient db;
  private final Roles roles;
  private final Invitations invitations;

  Bootstrap(BootstrapProperties properties, JdbcClient db, Roles roles, Invitations invitations) {
    this.properties = properties;
    this.db = db;
    this.roles = roles;
    this.invitations = invitations;
  }

  @Override
  @Transactional
  public void run(ApplicationArguments args) {
    if (isEmpty(properties.superAdminEmail())) {
      return;
    }
    if (isEmpty(properties.organizationName()) || isEmpty(properties.organizationDomain())) {
      throw new IllegalStateException(
          "Set BOOTSTRAP_ORGANIZATION_NAME and BOOTSTRAP_ORGANIZATION_DOMAIN");
    }
    // Несколько экземпляров api могут стартовать одновременно.
    db.sql("select pg_advisory_xact_lock(?)").param(LOCK).query((rs, row) -> 0).list();
    UUID organization = organization();
    boolean invited =
        invitations.active().stream()
            .anyMatch(i ->
                i.grant().role() == Role.SUPER_ADMIN && i.grant().scopeId().equals(organization));
    if (roles.hasSuperAdmin(organization) || invited) {
      return;
    }
    invitations.invite(
        properties.superAdminEmail().strip(),
        new RoleGrant(Role.SUPER_ADMIN, Roles.scopeTypeOf(Role.SUPER_ADMIN), organization),
        null,
        MailLocale.ru);
    log.info("Invitation for the first SUPER_ADMIN is on its way");
  }

  private UUID organization() {
    return db.sql("select id from organizations where lower(domain) = lower(?)")
        .param(properties.organizationDomain().strip())
        .query(UUID.class)
        .optional()
        .orElseGet(() ->
            db.sql("insert into organizations (name, domain) values (?, ?) returning id")
                .params(
                    properties.organizationName().strip(), properties.organizationDomain().strip())
                .query(UUID.class)
                .single());
  }

  private static boolean isEmpty(String value) {
    return value == null || value.isBlank();
  }
}
