package kz.mezun.auth;

import java.util.Locale;

/** Язык письма и страниц, на которые оно ведёт. */
enum MailLocale {
  ru,
  kk;

  Locale toLocale() {
    return Locale.forLanguageTag(name());
  }
}
