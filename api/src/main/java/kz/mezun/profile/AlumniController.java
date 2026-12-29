package kz.mezun.profile;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import kz.mezun.common.ApiException;
import kz.mezun.common.OptionalField;
import kz.mezun.common.PageResponse;
import kz.mezun.common.Text;
import kz.mezun.membership.Members;
import kz.mezun.membership.MembershipInfo;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Выпускники своего лицея. Скрытых полей в ответе нет, даже для админов. */
@RestController
@RequestMapping("/api/v1")
class AlumniController {

  record AlumnusSummary(
      UUID userId,
      String fullName,
      int graduationYear,
      @Schema(nullable = true) String className,
      @Schema(nullable = true) String job,
      @Schema(nullable = true) Industry industry,
      List<String> skills,
      @Schema(nullable = true) UUID photoId,
      @OptionalField String city) {}

  record AlumnusCard(
      UUID userId,
      String fullName,
      String mezunId,
      UUID schoolId,
      String schoolName,
      int graduationYear,
      @Schema(nullable = true) String className,
      @Schema(nullable = true) String job,
      @Schema(nullable = true) Industry industry,
      @Schema(nullable = true) String about,
      List<String> skills,
      @Schema(nullable = true) UUID photoId,
      @OptionalField String city,
      @OptionalField String phone,
      @OptionalField String email) {}

  private final Members members;
  private final ProfileStore store;
  private final Profiles profiles;
  private final EmailDirectory emails;

  AlumniController(Members members, ProfileStore store, Profiles profiles, EmailDirectory emails) {
    this.members = members;
    this.store = store;
    this.profiles = profiles;
    this.emails = emails;
  }

  @GetMapping("/schools/{id}/alumni")
  PageResponse<AlumnusSummary> list(
      @PathVariable UUID id,
      @RequestParam(required = false) @Size(max = 100) String q,
      @RequestParam(required = false) Integer year,
      @RequestParam(required = false) @Size(max = 80) String city,
      @RequestParam(required = false) Industry industry,
      @RequestParam(required = false) @Size(max = 40) String skill,
      @RequestParam(defaultValue = "0") @Min(0) @Max(10_000) int page,
      @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
    var filter =
        new ProfileStore.Filter(Text.clean(q), Text.clean(city), industry, Text.clean(skill));
    List<UUID> visible = members.visibleIn(id, year);
    List<Profile> found = store.search(visible, filter, page, size);
    Map<UUID, MembershipInfo> memberships =
        members.of(found.stream().map(Profile::userId).toList()).stream()
            .collect(Collectors.toMap(MembershipInfo::userId, Function.identity()));
    return new PageResponse<>(
        found.stream()
            .filter(p -> memberships.containsKey(p.userId()))
            .map(p -> summary(p, memberships.get(p.userId())))
            .toList(),
        page,
        size,
        store.count(visible, filter));
  }

  @GetMapping("/alumni/{userId}")
  AlumnusCard card(@PathVariable UUID userId) {
    MembershipInfo membership = members.visible(userId);
    Profile p = store.find(userId).orElseThrow(ApiException::notFound);
    return new AlumnusCard(
        p.userId(),
        p.fullName(),
        membership.mezunId(),
        membership.generation().school().id(),
        membership.generation().school().name(),
        membership.generation().graduationYear(),
        membership.className(),
        p.job(),
        p.industry(),
        p.about(),
        p.skills(),
        p.photoId(),
        p.showCity() ? p.city() : null,
        p.showPhone() ? p.phone() : null,
        p.showEmail() ? emails.emailOf(userId) : null);
  }

  @GetMapping(value = "/alumni/{userId}/photo", produces = MediaType.IMAGE_JPEG_VALUE)
  byte[] photo(@PathVariable UUID userId) {
    members.visible(userId);
    return profiles.photo(userId);
  }

  private static AlumnusSummary summary(Profile p, MembershipInfo membership) {
    return new AlumnusSummary(
        p.userId(),
        p.fullName(),
        membership.generation().graduationYear(),
        membership.className(),
        p.job(),
        p.industry(),
        p.skills(),
        p.photoId(),
        p.showCity() ? p.city() : null);
  }
}
