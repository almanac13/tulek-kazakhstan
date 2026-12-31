import { getFormatter, getTranslations } from "next-intl/server";
import { notFound } from "next/navigation";
import { PageTitle } from "@/components/page";
import { PAGE_SIZE, Pager, pageNumber } from "@/components/pager";
import { apiGet, requireMe } from "@/lib/api-server";
import type { components } from "@/lib/api-types";
import { Queue } from "./queue";

export default async function ApplicationsPage({
  searchParams,
}: {
  searchParams: Promise<{ page?: string | string[] }>;
}) {
  const me = await requireMe();
  if (me.roles.length === 0) notFound();
  const page = pageNumber((await searchParams).page);
  const [t, format, queue] = await Promise.all([
    getTranslations("queue"),
    getFormatter(),
    apiGet<components["schemas"]["PageResponseApplicationView"]>(
      `/admin/memberships?status=pending&page=${page}&size=${PAGE_SIZE}`,
    ),
  ]);

  return (
    <div className="space-y-6">
      <PageTitle>{t("heading")}</PageTitle>
      <p className="text-slate-700">{t("total", { count: queue.total })}</p>
      <Queue
        items={queue.items.map((item) => ({
          ...item,
          submitted: format.dateTime(new Date(item.submittedAt), { dateStyle: "medium", timeStyle: "short" }),
        }))}
      />
      <Pager page={page} total={queue.total} href={(n) => `/admin/applications?page=${n}`} />
    </div>
  );
}
