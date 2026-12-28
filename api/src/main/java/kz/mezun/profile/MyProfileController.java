package kz.mezun.profile;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.UUID;
import kz.mezun.common.CurrentUser;
import kz.mezun.common.Text;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Свой профиль. Доступен и до подтверждения заявки. */
@RestController
@RequestMapping("/api/v1/me")
class MyProfileController {

  record MyProfile(
      String fullName,
      @Schema(nullable = true) String city,
      @Schema(nullable = true) String job,
      @Schema(nullable = true) Industry industry,
      @Schema(nullable = true) String about,
      List<String> skills,
      @Schema(nullable = true) String phone,
      boolean showPhone,
      boolean showEmail,
      boolean showCity,
      @Schema(nullable = true) UUID photoId) {}

  /** Поля формы целиком: null очищает поле. */
  record UpdateProfileRequest(
      @NotBlank @Size(max = 120) String fullName,
      @Schema(nullable = true) @Size(max = 80) String city,
      @Schema(nullable = true) @Size(max = 120) String job,
      @Schema(nullable = true) Industry industry,
      @Schema(nullable = true) @Size(max = 1000) String about,
      @NotNull @Size(max = 20) List<@NotBlank @Size(max = 40) String> skills,
      @Schema(nullable = true) @Pattern(regexp = "\\s*|\\s*\\+?[0-9 ()-]{5,25}\\s*") String phone,
      @NotNull Boolean showPhone,
      @NotNull Boolean showEmail,
      @NotNull Boolean showCity) {

    @Override
    public String toString() {
      return "UpdateProfileRequest";
    }
  }

  private final Profiles profiles;

  MyProfileController(Profiles profiles) {
    this.profiles = profiles;
  }

  @GetMapping("/profile")
  MyProfile get() {
    return view(profiles.own());
  }

  @PatchMapping("/profile")
  MyProfile update(@Valid @RequestBody UpdateProfileRequest body) {
    profiles.update(
        new Profile(
            CurrentUser.id(),
            body.fullName().strip(),
            Text.clean(body.city()),
            Text.clean(body.job()),
            body.industry(),
            Text.clean(body.about()),
            List.copyOf(new LinkedHashSet<>(body.skills().stream().map(String::strip).toList())),
            Text.clean(body.phone()),
            body.showPhone(),
            body.showEmail(),
            body.showCity(),
            null));
    return view(profiles.own());
  }

  @PutMapping(value = "/photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void uploadPhoto(@RequestParam MultipartFile file) throws IOException {
    profiles.uploadPhoto(file.getBytes());
  }

  @DeleteMapping("/photo")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void removePhoto() {
    profiles.removePhoto();
  }

  @GetMapping(value = "/photo", produces = MediaType.IMAGE_JPEG_VALUE)
  byte[] photo() {
    return profiles.photo(CurrentUser.id());
  }

  private static MyProfile view(Profile p) {
    return new MyProfile(
        p.fullName(),
        p.city(),
        p.job(),
        p.industry(),
        p.about(),
        p.skills(),
        p.phone(),
        p.showPhone(),
        p.showEmail(),
        p.showCity(),
        p.photoId());
  }
}
