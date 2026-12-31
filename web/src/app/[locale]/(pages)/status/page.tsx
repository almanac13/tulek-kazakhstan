import { getTranslations } from "next-intl/server";
import { connection } from "next/server";
import { PageTitle } from "@/components/page";
import { RefreshButton } from "@/components/refresh-button";
import { fetchApiStatus } from "@/lib/api-status";

export default async function StatusPage() {
  await connection();
  const [t, status] = await Promise.all([getTranslations("status"), fetchApiStatus()]);
  const up = status === "up";

  return (
    <>
      <PageTitle>{t("heading")}</PageTitle>
      <p className="mt-3 text-slate-700">{t("intro")}</p>
      <div role="status" className="mt-8 border-l-4 border-brand pl-4 data-[up=false]:border-danger" data-up={up}>
        <p className="text-slate-700">{t("api")}</p>
        <p className={`text-xl font-bold ${up ? "text-brand" : "text-danger"}`}>
          {up ? t("up") : t("down")}
        </p>
        {!up && <p className="mt-1 text-slate-700">{t("downHint")}</p>}
      </div>
      <RefreshButton />
    </>
  );
}
