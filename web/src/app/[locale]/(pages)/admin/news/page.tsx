import { getFormatter, getTranslations } from "next-intl/server";
import { notFound } from "next/navigation";
import { ButtonLink, PageTitle } from "@/components/page";
import { PAGE_SIZE, Pager, pageNumber } from "@/components/pager";
import { Link } from "@/i18n/navigation";
import { apiGet, isAdmin, requireMe } from "@/lib/api-server";
import type { components } from "@/lib/api-types";

export default async function ManageNewsPage({
  searchParams,
}: {
  searchParams: Promise<{ page?: string | string[] }>;
}) {
  const me = await requireMe();
  if (!isAdmin(me)) notFound();
  const page = pageNumber((await searchParams).page);
  const [t, format, news] = await Promise.all([
    getTranslations("manageNews"),
    getFormatter(),
    apiGet<components["schemas"]["PageResponseManagedNews"]>(`/admin/news?page=${page}&size=${PAGE_SIZE}`),
  ]);
  return (
    <div className="space-y-6">
      <PageTitle>{t("heading")}</PageTitle>
      <ButtonLink href="/admin/news/new">{t("create")}</ButtonLink>
      {news.items.length === 0 ? (
        <p className="text-xl font-bold">{t("empty")}</p>
      ) : (
        <ul className="divide-y divide-slate-300 border-y border-slate-300">
          {news.items.map((item) => (
            <li key={item.id} className="space-y-1 py-4 break-words">
              <h2 className="text-lg font-bold">
                <Link href={`/admin/news/${item.id}`} className="text-brand underline">
                  {item.title}
                </Link>
              </h2>
              <p>{item.scopeName}</p>
              <p className="text-slate-600">
                {item.publishedAt
                  ? t("published", {
                      date: format.dateTime(new Date(item.publishedAt), { dateStyle: "long" }),
                    })
                  : t("draft")}
              </p>
            </li>
          ))}
        </ul>
      )}
      <Pager page={page} total={news.total} href={(next) => `/admin/news?page=${next}`} />
    </div>
  );
}
