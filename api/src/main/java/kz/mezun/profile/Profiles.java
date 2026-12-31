package kz.mezun.profile;

import java.time.Duration;
import java.util.Base64;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import kz.mezun.audit.AuditLog;
import kz.mezun.common.ApiException;
import kz.mezun.common.PersonalData;
import kz.mezun.common.RateLimiter;
import kz.mezun.file.Photos;
import kz.mezun.membership.AccessService;
import kz.mezun.membership.ApplicantNames;
import kz.mezun.membership.MembershipStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class Profiles implements ApplicantNames, PersonalData {

  /** Распаковка фото занимает процессор и память. */
  private static final int UPLOADS_PER_HOUR = 20;

  private final ProfileStore store;
  private final Photos photos;
  private final AccessService access;
  private final AuditLog audit;
  private final TransactionTemplate transaction;
  private final RateLimiter limiter;

  Profiles(
      ProfileStore store,
      Photos photos,
      AccessService access,
      AuditLog audit,
      TransactionTemplate transaction,
      RateLimiter limiter) {
    this.store = store;
    this.photos = photos;
    this.access = access;
    this.audit = audit;
    this.transaction = transaction;
    this.limiter = limiter;
  }

  @Transactional
  public void create(UUID userId, String fullName) {
    store.create(userId, fullName);
  }

  public String nameOf(UUID userId) {
    return namesOf(List.of(userId)).getOrDefault(userId, "");
  }

  @Override
  public Map<UUID, String> namesOf(Collection<UUID> userIds) {
    return store.findAll(userIds).stream()
        .collect(Collectors.toMap(Profile::userId, Profile::fullName));
  }

  Profile own() {
    return store.find(access.current().userId()).orElseThrow(ApiException::notFound);
  }

  /** Имя проверял человек, поэтому его смена после подтверждения остаётся в журнале. */
  @Transactional
  void update(Profile changed) {
    boolean renamed = !own().fullName().equals(changed.fullName());
    store.update(changed);
    if (renamed) {
      access
          .current()
          .membership()
          .filter(m -> m.status() == MembershipStatus.approved)
          .ifPresent(m ->
              audit.record(
                  changed.userId(),
                  AuditLog.Action.NAME_CHANGED,
                  "user",
                  changed.userId(),
                  "generation",
                  m.generation().id()));
    }
  }

  void uploadPhoto(byte[] original) {
    UUID userId = access.current().userId();
    limiter.acquire("photo", userId.toString(), UPLOADS_PER_HOUR, Duration.ofHours(1));
    UUID uploaded = photos.upload(original);
    transaction.executeWithoutResult(status -> {
      photos.attach(uploaded);
      store.replacePhoto(userId, uploaded).ifPresent(photos::discard);
    });
  }

  @Transactional
  void removePhoto() {
    store.replacePhoto(access.current().userId(), null).ifPresent(photos::discard);
  }

  byte[] photo(UUID userId) {
    return store
        .find(userId)
        .map(Profile::photoId)
        .map(photos::read)
        .orElseThrow(ApiException::notFound);
  }

  @Override
  public String section() {
    return "profile";
  }

  @Override
  public Object export(UUID userId) {
    Profile profile = store.find(userId).orElseThrow();
    var fields = new LinkedHashMap<String, Object>();
    fields.put("fullName", profile.fullName());
    fields.put("city", profile.city());
    fields.put("job", profile.job());
    fields.put("industry", profile.industry());
    fields.put("about", profile.about());
    fields.put("skills", profile.skills());
    fields.put("phone", profile.phone());
    fields.put("showPhone", profile.showPhone());
    fields.put("showEmail", profile.showEmail());
    fields.put("showCity", profile.showCity());
    fields.put(
        "photoJpegBase64",
        profile.photoId() == null
            ? null
            : Base64.getEncoder().encodeToString(photos.read(profile.photoId())));
    return fields;
  }

  @Override
  public void delete(UUID userId) {
    store.replacePhoto(userId, null).ifPresent(photos::discard);
    store.delete(userId);
  }
}
