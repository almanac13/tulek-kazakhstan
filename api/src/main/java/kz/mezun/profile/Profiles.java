package kz.mezun.profile;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import kz.mezun.membership.ApplicantNames;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class Profiles implements ApplicantNames {

  private final ProfileRepository profiles;

  Profiles(ProfileRepository profiles) {
    this.profiles = profiles;
  }

  @Transactional
  public void create(UUID userId, String fullName) {
    profiles.save(new Profile(userId, fullName));
  }

  public String nameOf(UUID userId) {
    return namesOf(List.of(userId)).getOrDefault(userId, "");
  }

  @Override
  public Map<UUID, String> namesOf(Collection<UUID> userIds) {
    return profiles.findAllById(userIds).stream()
        .collect(Collectors.toMap(Profile::userId, Profile::fullName));
  }
}
