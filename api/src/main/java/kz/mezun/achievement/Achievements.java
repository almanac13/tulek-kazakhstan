package kz.mezun.achievement;

import java.net.URI;
import java.net.URISyntaxException;
import java.time.Duration;
import java.time.Year;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import kz.mezun.audit.AuditLog;
import kz.mezun.common.ApiException;
import kz.mezun.common.RateLimiter;
import kz.mezun.membership.Access;
import kz.mezun.membership.AccessService;
import kz.mezun.membership.Members;
import kz.mezun.membership.MembershipStatus;
import kz.mezun.organization.SchoolInfo;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Достижения видны внутри лицея автора, тем же людям, что и список выпускников. */
@Service
public class Achievements {

  private static final int PER_HOUR = 20;

  private final AchievementStore store;
  private final AccessService access;
  private final Members members;
  private final RateLimiter limiter;
  private final AuditLog audit;

  Achievements(
      AchievementStore store,
      AccessService access,
      Members members,
      RateLimiter limiter,
      AuditLog audit) {
    this.store = store;
    this.access = access;
    this.members = members;
    this.limiter = limiter;
    this.audit = audit;
  }

  Achievement add(AchievementCategory category, int year, String title, @Nullable String url) {
    Access author = access.current();
    if (!author.isApproved()) {
      throw ApiException.forbidden("not_approved");
    }
    if (year > Year.now(ZoneOffset.UTC).getValue()) {
      throw ApiException.badRequest("year_in_future");
    }
    if (url != null && !isWebAddress(url)) {
      throw ApiException.badRequest("url_invalid");
    }
    limiter.acquire("achievement", author.userId().toString(), PER_HOUR, Duration.ofHours(1));
    UUID organization = author.membership().orElseThrow().generation().school().organizationId();
    return store
        .find(store.create(organization, author.userId(), category, year, title, url))
        .orElseThrow();
  }

  void remove(UUID id) {
    if (!store.deleteOwn(id, access.current().userId())) {
      throw ApiException.notFound();
    }
  }

  @Transactional
  void setHidden(UUID id, boolean hidden) {
    Access admin = access.current();
    if (admin.roles().stream().noneMatch(grant -> grant.role().isAdmin())) {
      throw ApiException.forbidden("not_admin");
    }
    Achievement achievement = store.find(id).orElseThrow(ApiException::notFound);
    SchoolInfo school =
        access
            .of(achievement.userId())
            .membership()
            .map(m -> m.generation().school())
            .filter(admin::canAdminister)
            .orElseThrow(ApiException::notFound);
    if (store.setHidden(id, hidden)) {
      audit.record(
          admin.userId(),
          hidden ? AuditLog.Action.ACHIEVEMENT_HIDDEN : AuditLog.Action.ACHIEVEMENT_RESTORED,
          "achievement",
          id,
          "school",
          school.id());
    }
  }

  /** Достижение, на которое можно пожаловаться. Скрытое для остальных не существует. */
  public Achievement visible(UUID id) {
    return store
        .find(id)
        .filter(found -> !found.hidden())
        .filter(found -> members.visible(found.userId()).status() == MembershipStatus.approved)
        .orElseThrow(ApiException::notFound);
  }

  /** Без проверки прав, для модерации. */
  public Map<UUID, Achievement> byIds(Collection<UUID> ids) {
    return store.findAll(ids).stream()
        .collect(Collectors.toMap(Achievement::id, Function.identity()));
  }

  /** Только http и https: ссылка javascript: выполнилась бы в браузере читателя. */
  private static boolean isWebAddress(String url) {
    try {
      URI uri = new URI(url);
      return List.of("http", "https")
              .contains(String.valueOf(uri.getScheme()).toLowerCase(Locale.ROOT))
          && uri.getHost() != null
          && uri.getUserInfo() == null;
    } catch (URISyntaxException e) {
      return false;
    }
  }
}
