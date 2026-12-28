import { getFormatter, getTranslations } from "next-intl/server";
import { notFound } from "next/navigation";
import { PageTitle } from "@/components/page";
import { apiGet, requireMe } from "@/lib/api-server";
import type { components } from "@/lib/api-types";
import { RotateCode } from "./rotate-code";

export default async function AccessCodesPage() {
  const me = await requireMe();
  if (!me.roles.some((grant) => grant.role !== "AMBASSADOR")) notFound();
  const [t, format, schools] = await Promise.all([
    getTranslations("codes"),
    getFormatter(),
    apiGet<components["schemas"]["ManagedSchool"][]>("/admin/schools"),
  ]);
  const now = new Date();

  function validity(expiresAt: string | null) {
    if (!expiresAt) return t("none");
    const date = new Date(expiresAt);
    return t(date > now ? "expires" : "expired", { date: format.dateTime(date, { dateStyle: "long" }) });
  }

  return (
    <div className="space-y-6">
      <PageTitle>{t("heading")}</PageTitle>
      <p className="text-slate-700">{t("intro")}</p>
      {schools.length === 0 && <p className="text-xl font-bold">{t("empty")}</p>}
      <ul className="divide-y divide-slate-300 border-y border-slate-300">
        {schools.map((school) => (
          <li key={school.id} className="space-y-3 py-5">
            <h2 className="text-lg font-bold">
              {school.name}, {school.city}
            </h2>
            <p>{validity(school.codeExpiresAt)}</p>
            <RotateCode schoolId={school.id} schoolName={school.name} />
          </li>
        ))}
      </ul>
    </div>
  );
}
