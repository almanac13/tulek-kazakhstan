package kz.mezun.common;

import org.jspecify.annotations.Nullable;

/** Необязательные текстовые поля форм. */
public final class Text {

  private Text() {}

  /** Без пробелов по краям, пустая строка превращается в null. */
  public static @Nullable String clean(@Nullable String value) {
    return value == null || value.isBlank() ? null : value.strip();
  }
}
