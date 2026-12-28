import { getTranslations } from "next-intl/server";
import { Link } from "@/i18n/navigation";
import { getMe } from "@/lib/api-server";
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
          {me.roles.length > 0 && (
            <Link href="/admin/applications" className={link}>
              {t("applications")}
            </Link>
          )}
          {me.roles.some((grant) => grant.role !== "AMBASSADOR") && (
            <Link href="/admin/access-codes" className={link}>
              {t("codes")}
            </Link>
          )}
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
