package kz.mezun.news;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import kz.mezun.common.IdList;
import kz.mezun.common.PersonalData;
import kz.mezun.membership.ScopeType;
import kz.mezun.membership.Scopes;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Таблица news. Черновики отдаёт только методам админки. */
@Repository
class NewsStore implements PersonalData {

  private static final String IN_SCOPES =
      " from news where scope_id = any(cast(string_to_array(:scopes, ',') as uuid[])) ";

  private final JdbcClient db;

  NewsStore(JdbcClient db) {
    this.db = db;
  }

  List<News> published(Collection<UUID> scopes, int page, int size) {
    return page("and status = 'published' order by published_at desc, id", scopes, page, size);
  }

  long countPublished(Collection<UUID> scopes) {
    return count("and status = 'published'", scopes);
  }

  Optional<News> findPublished(UUID id, Collection<UUID> scopes) {
    return find(id, scopes).filter(news -> news.status() == NewsStatus.published);
  }

  /** Вместе с черновиками, новые сверху. */
  List<News> all(Collection<UUID> scopes, int page, int size) {
    return page("order by created_at desc, id", scopes, page, size);
  }

  long countAll(Collection<UUID> scopes) {
    return count("", scopes);
  }

  Optional<News> find(UUID id, Collection<UUID> scopes) {
    return db.sql("select *" + IN_SCOPES + "and id = :id")
        .param("scopes", IdList.of(scopes))
        .param("id", id)
        .query((rs, row) -> map(rs))
        .optional();
  }

  UUID create(Scopes.Scope scope, UUID authorId, String title, String body, boolean published) {
    return db.sql(
            """
            insert into news
                (organization_id, scope_type, scope_id, author_id, title, body, status, published_at)
            values (:organization, :scopeType, :scope, :author, :title, :body,
                case when :published then 'published' else 'draft' end,
                case when :published then now() end)
            returning id
            """)
        .param("organization", scope.organizationId())
        .param("scopeType", scope.type().name())
        .param("scope", scope.id())
        .param("author", authorId)
        .param("title", title)
        .param("body", body)
        .param("published", published)
        .query(UUID.class)
        .single();
  }

  /** Правка опубликованной новости не меняет её дату. */
  void update(UUID id, String title, String body, boolean published) {
    db.sql(
            """
            update news set title = :title, body = :body,
                status = case when :published then 'published' else 'draft' end,
                published_at = case when :published then coalesce(published_at, now()) end
            where id = :id
            """)
        .param("id", id)
        .param("title", title)
        .param("body", body)
        .param("published", published)
        .update();
  }

  private List<News> page(String rest, Collection<UUID> scopes, int page, int size) {
    return db.sql("select *" + IN_SCOPES + rest + " limit :size offset :offset")
        .param("scopes", IdList.of(scopes))
        .param("size", size)
        .param("offset", (long) page * size)
        .query((rs, row) -> map(rs))
        .list();
  }

  private long count(String rest, Collection<UUID> scopes) {
    return db.sql("select count(*)" + IN_SCOPES + rest)
        .param("scopes", IdList.of(scopes))
        .query(Long.class)
        .single();
  }

  private static News map(ResultSet rs) throws SQLException {
    Timestamp publishedAt = rs.getTimestamp("published_at");
    return new News(
        rs.getObject("id", UUID.class),
        ScopeType.valueOf(rs.getString("scope_type")),
        rs.getObject("scope_id", UUID.class),
        rs.getString("title"),
        rs.getString("body"),
        NewsStatus.valueOf(rs.getString("status")),
        publishedAt == null ? null : publishedAt.toInstant());
  }

  @Override
  public String section() {
    return "news";
  }

  @Override
  public Object export(UUID userId) {
    return Map.of(
        "written",
        db.sql(
                """
                select title, status, created_at as "createdAt" from news
                where author_id = ? order by created_at
                """)
            .param(userId)
            .query()
            .listOfRows());
  }

  /** Новости принадлежат лицею и остаются. */
  @Override
  public void delete(UUID userId) {}
}
