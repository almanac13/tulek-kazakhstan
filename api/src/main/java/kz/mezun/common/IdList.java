package kz.mezun.common;

import java.util.Collection;
import java.util.UUID;
import java.util.stream.Collectors;

/** Набор id одним параметром SQL: {@code = any(cast(string_to_array(:ids, ',') as uuid[]))}. */
public final class IdList {

  private IdList() {}

  public static String of(Collection<UUID> ids) {
    return ids.stream().map(UUID::toString).collect(Collectors.joining(","));
  }
}
