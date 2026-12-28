package kz.mezun.membership;

import java.util.UUID;

/** Роли пользователя изменились. Модуль auth завершает его сессии. */
public record RolesChanged(UUID userId) {}
