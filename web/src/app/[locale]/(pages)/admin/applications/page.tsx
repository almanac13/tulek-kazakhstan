import { getTranslations } from "next-intl/server";
import { notFound } from "next/navigation";
import { ButtonLink, PageTitle } from "@/components/page";
import { apiGet, requireMe } from "@/lib/api-server";
import type { components } from "@/lib/api-types";
import { Queue } from "./queue";

const PAGE_SIZE = 20;

export default async function ApplicationsPage({
  searchParams,
}: {
  searchParams: Promise<{ page?: string | string[] }>;
}) {
  const me = await requireMe();
  if (me.roles.length === 0) notFound();
  const requested = Number((await searchParams).page ?? 0);
  const page = Number.isInteger(requested) && requested >= 0 && requested <= 10_000 ? requested : 0;
  const [t, queue] = await Promise.all([
    getTranslations("queue"),
    apiGet<components["schemas"]["PageResponseApplicationView"]>(
      `/admin/memberships?status=pending&page=${page}&size=${PAGE_SIZE}`,
    ),
  ]);
  const hasNext = (page + 1) * PAGE_SIZE < queue.total;

  return (
    <div className="space-y-6">
      <PageTitle>{t("heading")}</PageTitle>
      <p className="text-slate-700">{t("total", { count: queue.total })}</p>
      <Queue items={queue.items} />
      {(page > 0 || hasNext) && (
        <nav aria-label={t("pages")} className="flex gap-3">
          {page > 0 && (
            <ButtonLink plain href={`/admin/applications?page=${page - 1}`}>
              {t("previous")}
            </ButtonLink>
          )}
          {hasNext && (
            <ButtonLink plain href={`/admin/applications?page=${page + 1}`}>
              {t("next")}
            </ButtonLink>
          )}
        </nav>
      )}
    </div>
  );
}
