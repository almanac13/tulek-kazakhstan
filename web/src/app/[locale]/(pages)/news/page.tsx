import { getFormatter, getTranslations } from "next-intl/server";
import { Closed } from "@/components/closed";
import { PageTitle } from "@/components/page";
import { PAGE_SIZE, Pager, pageNumber } from "@/components/pager";
import { Link } from "@/i18n/navigation";
import { apiGet, canRead, requireMe } from "@/lib/api-server";
import type { components } from "@/lib/api-types";

export default async function NewsPage({
  searchParams,
}: {
  searchParams: Promise<{ page?: string | string[] }>;
}) {
  const [me, t, format] = await Promise.all([requireMe(), getTranslations("news"), getFormatter()]);
  if (!canRead(me)) return <Closed heading={t("heading")} />;
  const page = pageNumber((await searchParams).page);
  const news = await apiGet<components["schemas"]["PageResponseNewsSummary"]>(
    `/news?page=${page}&size=${PAGE_SIZE}`,
  );

  return (
    <div className="space-y-6">
      <PageTitle>{t("heading")}</PageTitle>
      {news.items.length === 0 ? (
        <div>
          <p className="text-xl font-bold">{t("empty")}</p>
          <p className="mt-1 text-slate-700">{t("emptyBody")}</p>
        </div>
      ) : (
        <ul className="divide-y divide-slate-300 border-y border-slate-300">
          {news.items.map((item) => (
            <li key={item.id} className="max-w-prose space-y-2 py-5 break-words">
              <h2 className="text-xl font-bold">
                <Link href={`/news/${item.id}`} className="text-brand underline">
                  {item.title}
                </Link>
              </h2>
              <p className="text-sm text-slate-600">
                {format.dateTime(new Date(item.publishedAt), { dateStyle: "long" })} · {item.scopeName}
              </p>
              <p>{item.excerpt}</p>
            </li>
          ))}
        </ul>
      )}
      <Pager page={page} total={news.total} href={(next) => `/news?page=${next}`} />
    </div>
  );
}
