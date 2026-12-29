package kz.mezun.achievement;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import kz.mezun.common.CurrentUser;
import kz.mezun.common.PageResponse;
import kz.mezun.common.Text;
import kz.mezun.membership.Access;
import kz.mezun.membership.AccessService;
import kz.mezun.membership.Members;
import kz.mezun.membership.MembershipInfo;
import kz.mezun.organization.SchoolDirectory;
import kz.mezun.profile.Profiles;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
class AchievementController {

  record AchievementView(
      UUID id,
      UUID userId,
      String fullName,
      int graduationYear,
      AchievementCategory category,
      int year,
      String title,
      @Schema(nullable = true) String url,
      boolean mine,
      boolean hidden) {}

  record AddAchievementRequest(
      @NotNull AchievementCategory category,
      @NotNull @Min(1990) @Max(2100) Integer year,
      @NotBlank @Size(max = 200) String title,
      @Schema(nullable = true) @Size(max = 500) String url) {}

  record AddedAchievement(UUID id) {}

  private final Achievements achievements;
  private final AchievementStore store;
  private final Members members;
  private final Profiles profiles;
  private final AccessService access;
  private final SchoolDirectory directory;

  AchievementController(
      Achievements achievements,
      AchievementStore store,
      Members members,
      Profiles profiles,
      AccessService access,
      SchoolDirectory directory) {
    this.achievements = achievements;
    this.store = store;
    this.members = members;
    this.profiles = profiles;
    this.access = access;
    this.directory = directory;
  }

  @GetMapping("/achievements")
  PageResponse<AchievementView> list(
      @RequestParam UUID school,
      @RequestParam(required = false) AchievementCategory category,
      @RequestParam(required = false) Integer year,
      @RequestParam(defaultValue = "false") boolean mine,
      @RequestParam(defaultValue = "0") @Min(0) @Max(10_000) int page,
      @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
    List<UUID> authors = members.visibleIn(school, null);
    Access viewer = access.current();
    var filter =
        new AchievementStore.Filter(
            viewer.userId(),
            directory.school(school).filter(viewer::canAdminister).isPresent(),
            category,
            year,
            mine);
    List<Achievement> found = store.search(authors, filter, page, size);
    List<UUID> ids = found.stream().map(Achievement::userId).distinct().toList();
    Map<UUID, String> names = profiles.namesOf(ids);
    Map<UUID, MembershipInfo> memberships =
        members.of(ids).stream()
            .collect(Collectors.toMap(MembershipInfo::userId, Function.identity()));
    return new PageResponse<>(
        found.stream()
            .filter(a -> memberships.containsKey(a.userId()))
            .map(a ->
                new AchievementView(
                    a.id(),
                    a.userId(),
                    names.getOrDefault(a.userId(), ""),
                    memberships.get(a.userId()).generation().graduationYear(),
                    a.category(),
                    a.year(),
                    a.title(),
                    a.url(),
                    a.userId().equals(CurrentUser.id()),
                    a.hidden()))
            .toList(),
        page,
        size,
        store.count(authors, filter));
  }

  @PostMapping("/achievements")
  AddedAchievement add(@Valid @RequestBody AddAchievementRequest body) {
    return new AddedAchievement(
        achievements
            .add(body.category(), body.year(), body.title().strip(), Text.clean(body.url()))
            .id());
  }

  @DeleteMapping("/achievements/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void remove(@PathVariable UUID id) {
    achievements.remove(id);
  }

  @PostMapping("/admin/achievements/{id}/hide")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void hide(@PathVariable UUID id) {
    achievements.setHidden(id, true);
  }

  @PostMapping("/admin/achievements/{id}/restore")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void restore(@PathVariable UUID id) {
    achievements.setHidden(id, false);
  }
}
