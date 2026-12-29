package kz.mezun.achievement;

import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record Achievement(
    UUID id,
    UUID userId,
    AchievementCategory category,
    int year,
    String title,
    @Nullable String url,
    boolean hidden) {}
