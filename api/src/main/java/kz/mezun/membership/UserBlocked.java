package kz.mezun.membership;

import java.util.UUID;

/** Пользователь заблокирован. Модуль auth завершает его сессии. */
public record UserBlocked(UUID userId) {}
