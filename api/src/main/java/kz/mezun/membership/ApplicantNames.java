package kz.mezun.membership;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/** Имена для очереди заявок. Реализует модуль profile, чтобы модули не зависели друг от друга. */
public interface ApplicantNames {

  Map<UUID, String> namesOf(Collection<UUID> userIds);
}
