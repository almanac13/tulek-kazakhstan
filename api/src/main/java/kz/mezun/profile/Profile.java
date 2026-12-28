package kz.mezun.profile;

import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Профиль целиком, вместе со скрытыми полями. Наружу уходит только владельцу. */
record Profile(
    UUID userId,
    String fullName,
    @Nullable String city,
    @Nullable String job,
    @Nullable Industry industry,
    @Nullable String about,
    List<String> skills,
    @Nullable String phone,
    boolean showPhone,
    boolean showEmail,
    boolean showCity,
    @Nullable UUID photoId) {}
