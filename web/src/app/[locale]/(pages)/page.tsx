import { getLocale, getTranslations } from "next-intl/server";
import { ButtonLink, PageTitle } from "@/components/page";
import { redirect } from "@/i18n/navigation";
import { getMe } from "@/lib/api-server";

export default async function HomePage() {
  const me = await getMe();
  if (me) {
    redirect({
      href: me.roles.length > 0 ? "/admin/applications" : "/application",
      locale: await getLocale(),
    });
  }
  const t = await getTranslations("home");
  return (
    <>
      <PageTitle>{t("heading")}</PageTitle>
      <p className="mt-4 max-w-prose text-lg text-slate-700">{t("intro")}</p>
      <div className="mt-8 flex flex-wrap gap-3">
        <ButtonLink href="/register">{t("apply")}</ButtonLink>
        <ButtonLink href="/login" plain>
          {t("login")}
        </ButtonLink>
      </div>
    </>
  );
}
