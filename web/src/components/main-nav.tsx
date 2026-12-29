import { getTranslations } from "next-intl/server";
import { Link } from "@/i18n/navigation";
import { canRead, canSeeAlumni, canSeeFund, getMe, isAdmin, isSuperAdmin } from "@/lib/api-server";
import { LogoutButton } from "./logout-button";

/** Ссылки только помогают найти раздел. Доступ проверяет api. */
export async function MainNav() {
  // Без api шапка остаётся рабочей, об ошибке скажет сама страница.
  const [t, me] = await Promise.all([getTranslations("nav"), getMe().catch(() => null)]);
  const link = (href: string, label: string) => (
    <Link href={href} className="py-2 text-brand hover:underline">
      {label}
    </Link>
  );
  const row = "flex flex-wrap gap-x-5";
  if (!me) {
    return (
      <nav aria-label={t("menu")} className={row}>
        {link("/login", t("login"))}
      </nav>
    );
  }
  return (
    <div className="space-y-1">
      <nav aria-label={t("menu")} className={row}>
        {canRead(me) && link("/news", t("news"))}
        {canRead(me) && link("/events", t("events"))}
        {canSeeAlumni(me) && link("/alumni", t("alumni"))}
        {canSeeAlumni(me) && link("/achievements", t("achievements"))}
        {canSeeFund(me) && link("/fund", t("fund"))}
        {me.memberships.length > 0 && link("/application", t("myApplication"))}
        {link("/profile", t("profile"))}
        <LogoutButton />
      </nav>
      {me.roles.length > 0 && (
        <nav aria-label={t("admin")} className={`${row} border-t border-slate-300`}>
          {link("/admin/applications", t("applications"))}
          {isAdmin(me) && link("/admin/news", t("manageNews"))}
          {link("/admin/events", t("manageEvents"))}
          {isAdmin(me) && link("/admin/fund", t("manageFund"))}
          {isAdmin(me) && link("/admin/reports", t("reports"))}
          {isAdmin(me) && link("/admin/blocked", t("blocked"))}
          {isAdmin(me) && link("/admin/access-codes", t("codes"))}
          {isSuperAdmin(me) && link("/admin/roles", t("roles"))}
          {isSuperAdmin(me) && link("/admin/journal", t("journal"))}
        </nav>
      )}
    </div>
  );
}
