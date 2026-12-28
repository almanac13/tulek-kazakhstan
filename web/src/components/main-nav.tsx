import { getTranslations } from "next-intl/server";
import { Link } from "@/i18n/navigation";
import { canSeeAlumni, getMe, isAdmin } from "@/lib/api-server";
import { LogoutButton } from "./logout-button";

/** Ссылки только помогают найти раздел. Доступ проверяет api. */
export async function MainNav() {
  // Без api шапка остаётся рабочей, об ошибке скажет сама страница.
  const [t, me] = await Promise.all([getTranslations("nav"), getMe().catch(() => null)]);
  const link = "py-2 text-brand hover:underline";
  return (
    <nav aria-label={t("menu")} className="flex flex-wrap gap-x-5">
      {me ? (
        <>
          {me.memberships.length > 0 && (
            <Link href="/application" className={link}>
              {t("myApplication")}
            </Link>
          )}
          {canSeeAlumni(me) && (
            <Link href="/alumni" className={link}>
              {t("alumni")}
            </Link>
          )}
          {me.roles.length > 0 && (
            <Link href="/admin/applications" className={link}>
              {t("applications")}
            </Link>
          )}
          {isAdmin(me) && (
            <Link href="/admin/access-codes" className={link}>
              {t("codes")}
            </Link>
          )}
          {me.roles.some((grant) => grant.role === "SUPER_ADMIN") && (
            <Link href="/admin/roles" className={link}>
              {t("roles")}
            </Link>
          )}
          <Link href="/profile" className={link}>
            {t("profile")}
          </Link>
          <LogoutButton />
        </>
      ) : (
        <Link href="/login" className={link}>
          {t("login")}
        </Link>
      )}
    </nav>
  );
}
