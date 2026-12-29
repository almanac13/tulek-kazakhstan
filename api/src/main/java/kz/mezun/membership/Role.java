package kz.mezun.membership;

/** По возрастанию полномочий: порядок используется при сравнении. */
public enum Role {
  AMBASSADOR,
  SCHOOL_ADMIN,
  SUPER_ADMIN;

  /** Управляет лицеем или организацией, а не только своим выпуском. */
  public boolean isAdmin() {
    return this != AMBASSADOR;
  }
}
