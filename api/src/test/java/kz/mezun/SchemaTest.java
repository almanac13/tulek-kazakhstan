package kz.mezun;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

/** Правила, которые держит сама база. Каждый тест нарушает ровно одно, последним запросом. */
@SpringBootTest
@Import(PostgresTestConfiguration.class)
@Transactional
class SchemaTest {

  @Autowired private JdbcClient db;

  private UUID organization;
  private UUID school;
  private UUID generation;
  private UUID alice;
  private UUID bob;

  @BeforeEach
  void setUp() {
    organization =
        id("insert into organizations (name, domain) values ('Org', 'org.example') returning id");
    school = school("AAA");
    generation = generation(2024);
    alice = user("alice@org.example");
    bob = user("bob@org.example");
  }

  @Test
  void localSeedIsNotLoadedByDefault() {
    assertThat(
            db.sql("select count(*) from users where email like '%@mezun.example'")
                .query(Long.class)
                .single())
        .isZero();
  }

  @Test
  void emailIsUniqueIgnoringCase() {
    violates("users_email_key", () -> user("ALICE@org.example"));
  }

  @Test
  void schoolPrefixIsUnique() {
    violates("schools_prefix_key", () -> school("AAA"));
  }

  @Test
  void graduationYearIsUniqueWithinSchool() {
    violates("generations_school_id_graduation_year_key", () -> generation(2024));
  }

  @Test
  void schoolHasOneActiveCode() {
    accessCode(1);
    violates("access_codes_one_active_per_school", () -> accessCode(2));
  }

  @Test
  void revokedCodeAllowsNewOne() {
    accessCode(1);
    db.sql("update access_codes set revoked_at = now()").update();
    accessCode(2);
    assertThat(db.sql("select count(*) from access_codes").query(Long.class).single()).isEqualTo(2);
  }

  @Test
  void userAppliesToGenerationOnce() {
    pending(alice);
    violates("memberships_user_id_generation_id_key", () -> pending(alice));
  }

  @Test
  void mezunIdIsUnique() {
    pending(alice);
    pending(bob);
    UUID reviewer = user("reviewer@org.example");
    approve(alice, reviewer, "AAA-2024-0001");
    violates("memberships_mezun_id_key", () -> approve(bob, reviewer, "AAA-2024-0001"));
  }

  @Test
  void nobodyReviewsOwnApplication() {
    pending(alice);
    violates("memberships_no_self_review", () -> approve(alice, alice, "AAA-2024-0001"));
  }

  @Test
  void approvalRequiresMezunId() {
    pending(alice);
    violates("memberships_approved_complete", () -> approve(alice, bob, null));
  }

  @Test
  void rejectionRequiresReason() {
    pending(alice);
    violates(
        "memberships_rejected_has_reason",
        () ->
            db.sql(
                    "update memberships set status = 'rejected', reviewed_by = ?, reviewed_at = now()")
                .param(bob)
                .update());
  }

  @Test
  void roleMustMatchScope() {
    violates(
        "role_assignments_role_matches_scope", () -> grant("AMBASSADOR", "school", school, bob));
  }

  @Test
  void nobodyGrantsRoleToThemselves() {
    violates(
        "role_assignments_no_self_grant", () -> grant("SCHOOL_ADMIN", "school", school, alice));
  }

  @Test
  void roleGrantRecordsWhoGaveIt() {
    violates(
        "role_assignments_granted_by_required",
        () -> grant("SCHOOL_ADMIN", "school", school, null));
  }

  @Test
  void contactsAreHiddenByDefault() {
    db.sql("insert into profiles (user_id, full_name) values (?, 'Alice')").param(alice).update();
    assertThat(
            db.sql(
                    """
                    select not ((privacy ->> 'showPhone')::boolean
                        or (privacy ->> 'showEmail')::boolean
                        or (privacy ->> 'showCity')::boolean)
                    from profiles
                    """)
                .query(Boolean.class)
                .single())
        .isTrue();
  }

  private static void violates(String constraint, Runnable action) {
    assertThatThrownBy(action::run)
        .isInstanceOf(DataIntegrityViolationException.class)
        .hasMessageContaining(constraint);
  }

  private UUID id(String sql, Object... params) {
    return db.sql(sql).params(params).query(UUID.class).single();
  }

  private UUID school(String prefix) {
    return id(
        """
        insert into schools (organization_id, name, city, prefix)
        values (?, 'School', 'City', ?) returning id
        """,
        organization,
        prefix);
  }

  private UUID generation(int year) {
    return id(
        "insert into generations (school_id, graduation_year) values (?, ?) returning id",
        school,
        year);
  }

  private UUID user(String email) {
    return id("insert into users (email, password_hash) values (?, 'x') returning id", email);
  }

  private void accessCode(int fill) {
    byte[] hash = new byte[32];
    hash[0] = (byte) fill;
    id(
        """
        insert into access_codes (school_id, code_hash, expires_at)
        values (?, ?, now() + interval '1 day') returning id
        """,
        school,
        hash);
  }

  private void pending(UUID user) {
    id(
        "insert into memberships (user_id, generation_id) values (?, ?) returning id",
        user,
        generation);
  }

  private void approve(UUID user, UUID reviewer, String mezunId) {
    db.sql(
            """
            update memberships
            set status = 'approved', reviewed_by = :reviewer, reviewed_at = now(),
                mezun_id = cast(:mezunId as text)
            where user_id = :user
            """)
        .param("reviewer", reviewer)
        .param("mezunId", mezunId)
        .param("user", user)
        .update();
  }

  private void grant(String role, String scopeType, UUID scopeId, UUID grantedBy) {
    db.sql(
            """
            insert into role_assignments (user_id, role, scope_type, scope_id, granted_by)
            values (:user, :role, :scopeType, :scopeId, cast(:grantedBy as uuid))
            """)
        .param("user", alice)
        .param("role", role)
        .param("scopeType", scopeType)
        .param("scopeId", scopeId)
        .param("grantedBy", grantedBy)
        .update();
  }
}
