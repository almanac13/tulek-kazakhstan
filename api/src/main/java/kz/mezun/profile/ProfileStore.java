package kz.mezun.profile;

import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.json.JsonMapper;

/** Таблица profiles. SQL нужен из-за массивов, jsonb и поиска с учётом приватности. */
@Repository
class ProfileStore {

  record Filter(
      @Nullable String query,
      @Nullable String city,
      @Nullable Industry industry,
      @Nullable String skill) {}

  /**
   * Скрытый город не участвует ни в фильтре, ни в общем поиске: иначе его можно подобрать по тому,
   * попал ли человек в выдачу. Сортировка тоже только по имени. ICU нужен, чтобы регистр кириллицы
   * и казахских букв не зависел от настроек сервера.
   */
  private static final String MATCHES =
      """
      from profiles p
      where p.user_id = any(cast(string_to_array(:users, ',') as uuid[]))
        and (cast(:query as text) is null
             or position(lower(:query collate "und-x-icu")
                         in lower(p.full_name collate "und-x-icu")) > 0
             or position(lower(:query collate "und-x-icu")
                         in lower(coalesce(p.job, '') collate "und-x-icu")) > 0
             or ((p.privacy ->> 'showCity')::boolean
                 and position(lower(:query collate "und-x-icu")
                              in lower(coalesce(p.city, '') collate "und-x-icu")) > 0))
        and (cast(:city as text) is null
             or ((p.privacy ->> 'showCity')::boolean
                 and lower(p.city collate "und-x-icu") = lower(:city collate "und-x-icu")))
        and (cast(:industry as text) is null or p.industry = :industry)
        and (cast(:skill as text) is null
             or exists (select 1 from unnest(p.skills) s
                        where lower(s collate "und-x-icu") = lower(:skill collate "und-x-icu")))
      """;

  private final JdbcClient db;
  private final JsonMapper json;

  ProfileStore(JdbcClient db, JsonMapper json) {
    this.db = db;
    this.json = json;
  }

  void create(UUID userId, String fullName) {
    db.sql("insert into profiles (user_id, full_name) values (?, ?)")
        .params(userId, fullName)
        .update();
  }

  Optional<Profile> find(UUID userId) {
    return findAll(List.of(userId)).stream().findFirst();
  }

  List<Profile> findAll(Collection<UUID> userIds) {
    if (userIds.isEmpty()) {
      return List.of();
    }
    return db.sql("select p.* from profiles p where p.user_id in (:ids)")
        .param("ids", userIds)
        .query((rs, row) -> map(rs))
        .list();
  }

  long count(Collection<UUID> userIds, Filter filter) {
    return bind("select count(*) " + MATCHES, userIds, filter).query(Long.class).single();
  }

  List<Profile> search(Collection<UUID> userIds, Filter filter, int page, int size) {
    return bind(
            "select p.* "
                + MATCHES
                + " order by p.full_name collate \"und-x-icu\", p.user_id limit :size offset :offset",
            userIds,
            filter)
        .param("size", size)
        .param("offset", (long) page * size)
        .query((rs, row) -> map(rs))
        .list();
  }

  private JdbcClient.StatementSpec bind(String sql, Collection<UUID> userIds, Filter filter) {
    return db.sql(sql)
        .param("users", String.join(",", userIds.stream().map(UUID::toString).toList()))
        .param("query", filter.query())
        .param("city", filter.city())
        .param("industry", filter.industry() == null ? null : filter.industry().name())
        .param("skill", filter.skill());
  }

  void update(Profile profile) {
    db.sql(
            """
            update profiles set
                full_name = :fullName, city = :city, job = :job, industry = :industry,
                about = :about,
                skills = array(select jsonb_array_elements_text(cast(:skills as jsonb))),
                contacts = jsonb_strip_nulls(
                    jsonb_build_object('phone', cast(:phone as text))),
                privacy = jsonb_build_object(
                    'showPhone', cast(:showPhone as boolean),
                    'showEmail', cast(:showEmail as boolean),
                    'showCity', cast(:showCity as boolean)),
                updated_at = now()
            where user_id = :userId
            """)
        .param("userId", profile.userId())
        .param("fullName", profile.fullName())
        .param("city", profile.city())
        .param("job", profile.job())
        .param("industry", profile.industry() == null ? null : profile.industry().name())
        .param("about", profile.about())
        .param("skills", json.writeValueAsString(profile.skills()))
        .param("phone", profile.phone())
        .param("showPhone", profile.showPhone())
        .param("showEmail", profile.showEmail())
        .param("showCity", profile.showCity())
        .update();
  }

  /** Меняет фото и возвращает прежнее. Блокировка строки упорядочивает одновременные загрузки. */
  Optional<UUID> replacePhoto(UUID userId, @Nullable UUID photoId) {
    Optional<UUID> previous =
        db.sql("select user_id, photo_id from profiles where user_id = ? for update")
            .param(userId)
            .query((rs, row) -> Optional.ofNullable(rs.getObject("photo_id", UUID.class)))
            .single();
    db.sql("update profiles set photo_id = cast(:photo as uuid) where user_id = :user")
        .param("photo", photoId)
        .param("user", userId)
        .update();
    return previous;
  }

  void delete(UUID userId) {
    db.sql("delete from profiles where user_id = ?").param(userId).update();
  }

  private Profile map(ResultSet rs) throws SQLException {
    var privacy = json.readTree(rs.getString("privacy"));
    var phone = json.readTree(rs.getString("contacts")).get("phone");
    String industry = rs.getString("industry");
    Array skills = rs.getArray("skills");
    return new Profile(
        rs.getObject("user_id", UUID.class),
        rs.getString("full_name"),
        rs.getString("city"),
        rs.getString("job"),
        industry == null ? null : Industry.valueOf(industry),
        rs.getString("about"),
        List.of((String[]) skills.getArray()),
        phone == null ? null : phone.asString(),
        privacy.path("showPhone").asBoolean(false),
        privacy.path("showEmail").asBoolean(false),
        privacy.path("showCity").asBoolean(false),
        rs.getObject("photo_id", UUID.class));
  }
}
