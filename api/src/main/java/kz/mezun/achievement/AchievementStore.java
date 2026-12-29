package kz.mezun.achievement;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import kz.mezun.common.IdList;
import kz.mezun.common.PersonalData;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Таблица achievements. */
@Repository
class AchievementStore implements PersonalData {

  /** {@code seesHidden}: админ видит скрытые, остальные только свои. */
  record Filter(
      UUID viewer,
      boolean seesHidden,
      @Nullable AchievementCategory category,
      @Nullable Integer year,
      boolean onlyMine) {}

  private static final String MATCHES =
      """
       from achievements
      where user_id = any(cast(string_to_array(:users, ',') as uuid[]))
        and (hidden_at is null or :seesHidden or user_id = :viewer)
        and (cast(:category as text) is null or category = :category)
        and (cast(:year as integer) is null or year = :year)
        and (not :onlyMine or user_id = :viewer)
      """;

  private final JdbcClient db;

  AchievementStore(JdbcClient db) {
    this.db = db;
  }

  List<Achievement> search(Collection<UUID> users, Filter filter, int page, int size) {
    return bind(
            "select *"
                + MATCHES
                + " order by year desc, created_at desc, id limit :size offset :offset",
            users,
            filter)
        .param("size", size)
        .param("offset", (long) page * size)
        .query((rs, row) -> map(rs))
        .list();
  }

  long count(Collection<UUID> users, Filter filter) {
    return bind("select count(*)" + MATCHES, users, filter).query(Long.class).single();
  }

  private JdbcClient.StatementSpec bind(String sql, Collection<UUID> users, Filter filter) {
    return db.sql(sql)
        .param("users", IdList.of(users))
        .param("viewer", filter.viewer())
        .param("seesHidden", filter.seesHidden())
        .param("category", filter.category() == null ? null : filter.category().name())
        .param("year", filter.year())
        .param("onlyMine", filter.onlyMine());
  }

  List<Achievement> findAll(Collection<UUID> ids) {
    return db.sql(
            "select * from achievements where id = any(cast(string_to_array(?, ',') as uuid[]))")
        .param(IdList.of(ids))
        .query((rs, row) -> map(rs))
        .list();
  }

  Optional<Achievement> find(UUID id) {
    return findAll(List.of(id)).stream().findFirst();
  }

  UUID create(
      UUID organizationId,
      UUID userId,
      AchievementCategory category,
      int year,
      String title,
      @Nullable String url) {
    return db.sql(
            """
            insert into achievements (organization_id, user_id, category, year, title, url)
            values (:organization, :user, :category, :year, :title, cast(:url as text)) returning id
            """)
        .param("organization", organizationId)
        .param("user", userId)
        .param("category", category.name())
        .param("year", year)
        .param("title", title)
        .param("url", url)
        .query(UUID.class)
        .single();
  }

  /** Сообщает, изменилось ли что-то. */
  boolean setHidden(UUID id, boolean hidden) {
    return db.sql(
                """
                update achievements set hidden_at = case when :hidden then now() end
                where id = :id and (hidden_at is not null) <> :hidden
                """)
            .param("id", id)
            .param("hidden", hidden)
            .update()
        > 0;
  }

  boolean deleteOwn(UUID id, UUID userId) {
    return db.sql("delete from achievements where id = ? and user_id = ?")
            .params(id, userId)
            .update()
        > 0;
  }

  private static Achievement map(ResultSet rs) throws SQLException {
    return new Achievement(
        rs.getObject("id", UUID.class),
        rs.getObject("user_id", UUID.class),
        AchievementCategory.valueOf(rs.getString("category")),
        rs.getInt("year"),
        rs.getString("title"),
        rs.getString("url"),
        rs.getTimestamp("hidden_at") != null);
  }

  @Override
  public String section() {
    return "achievements";
  }

  @Override
  public Object export(UUID userId) {
    List<Map<String, Object>> rows =
        db.sql(
                """
                select category, year, title, url, hidden_at is not null as hidden
                from achievements where user_id = ? order by year, id
                """)
            .param(userId)
            .query()
            .listOfRows();
    return rows;
  }

  @Override
  public void delete(UUID userId) {
    db.sql("delete from achievements where user_id = ?").param(userId).update();
  }
}
