package kz.mezun.auth;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import kz.mezun.audit.AuditLog;
import kz.mezun.common.ApiException;
import kz.mezun.common.CurrentUser;
import kz.mezun.membership.Role;
import kz.mezun.membership.RoleGrant;
import kz.mezun.membership.Roles;
import kz.mezun.membership.ScopeType;
import kz.mezun.profile.Profiles;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Приглашения на роль для людей без аккаунта: сотрудников лицея и первого SUPER_ADMIN. */
@Service
class Invitations {

  private static final Duration LINK_LIFETIME = Duration.ofDays(7);

  record Invitation(
      UUID id, String email, RoleGrant grant, @Nullable UUID invitedBy, Instant expiresAt) {

    @Override
    public String toString() {
      return "Invitation";
    }
  }

  private final JdbcClient db;
  private final AccountMail mail;
  private final UserRepository users;
  private final PasswordEncoder passwords;
  private final Profiles profiles;
  private final Consents consents;
  private final Roles roles;
  private final AuditLog audit;

  Invitations(
      JdbcClient db,
      AccountMail mail,
      UserRepository users,
      PasswordEncoder passwords,
      Profiles profiles,
      Consents consents,
      Roles roles,
      AuditLog audit) {
    this.db = db;
    this.mail = mail;
    this.users = users;
    this.passwords = passwords;
    this.profiles = profiles;
    this.consents = consents;
    this.roles = roles;
    this.audit = audit;
  }

  /**
   * Права пригласившего проверяет вызывающий код. Повторное приглашение отключает прежнюю ссылку.
   */
  @Transactional
  void invite(String email, RoleGrant grant, @Nullable UUID invitedBy, MailLocale locale) {
    String token = SecretToken.generate();
    UUID id =
        db.sql(
                """
                insert into role_invitations
                    (email, role, scope_type, scope_id, invited_by, token_hash, expires_at)
                values (:email, :role, :scopeType, :scope, cast(:invitedBy as uuid), :token,
                    now() + make_interval(secs => :lifetime))
                on conflict (lower(email), role, scope_id) do update
                set invited_by = excluded.invited_by, token_hash = excluded.token_hash,
                    expires_at = excluded.expires_at
                returning id
                """)
            .param("email", email)
            .param("role", grant.role().name())
            .param("scopeType", grant.scopeType().name())
            .param("scope", grant.scopeId())
            .param("invitedBy", invitedBy)
            .param("token", SecretToken.hash(token))
            .param("lifetime", LINK_LIFETIME.toSeconds())
            .query(UUID.class)
            .single();
    record(AuditLog.Action.INVITATION_SENT, invitedBy, id, grant);
    mail.invitation(email, locale, token);
  }

  List<Invitation> active() {
    return select("expires_at > now() order by created_at");
  }

  @Transactional
  void cancel(UUID id) {
    Invitation cancelled =
        select("id = ?", id).stream()
            .filter(invitation -> roles.isManaged(invitation.grant()))
            .findFirst()
            .orElseThrow(ApiException::notFound);
    db.sql("delete from role_invitations where id = ?").param(id).update();
    record(AuditLog.Action.INVITATION_CANCELLED, CurrentUser.id(), id, cancelled.grant());
  }

  private void record(
      AuditLog.Action action, @Nullable UUID actor, UUID invitation, RoleGrant grant) {
    audit.record(
        actor, action, "invitation", invitation, grant.scopeType().name(), grant.scopeId());
  }

  /** Создаёт аккаунт с ролью, без членства и без заявки. */
  @Transactional
  void accept(String token, String fullName, String password, String consentVersion) {
    Invitation invitation =
        select("token_hash = ? and expires_at > now() for update", SecretToken.hash(token)).stream()
            .filter(found -> users.findByEmail(found.email()).isEmpty())
            .findFirst()
            .orElseThrow(() -> ApiException.badRequest("link_invalid"));
    User user =
        users.saveAndFlush(new User(invitation.email(), passwords.encode(password), Instant.now()));
    profiles.create(user.id(), fullName);
    consents.accept(user.id(), consentVersion, Instant.now());
    roles.grantInvited(user.id(), invitation.grant(), invitation.invitedBy());
    db.sql("delete from role_invitations where id = ?").param(invitation.id()).update();
  }

  @Scheduled(fixedDelayString = "PT1H")
  @Transactional
  void purgeExpired() {
    db.sql("delete from role_invitations where expires_at < now()").update();
  }

  private List<Invitation> select(String condition, Object... params) {
    return db.sql("select * from role_invitations where " + condition)
        .params(params)
        .query((rs, row) ->
            new Invitation(
                rs.getObject("id", UUID.class),
                rs.getString("email"),
                new RoleGrant(
                    Role.valueOf(rs.getString("role")),
                    ScopeType.valueOf(rs.getString("scope_type")),
                    rs.getObject("scope_id", UUID.class)),
                rs.getObject("invited_by", UUID.class),
                rs.getTimestamp("expires_at").toInstant()))
        .list();
  }
}
