import { getFormatter, getTranslations } from "next-intl/server";
import { notFound } from "next/navigation";
import { PageTitle, TextLink } from "@/components/page";
import { apiGet, canRead, requireMe } from "@/lib/api-server";
import type { components } from "@/lib/api-types";
import { isUuid } from "@/lib/uuid";

export default async function ArticlePage({ params }: { params: Promise<{ id: string }> }) {
  const me = await requireMe();
  const { id } = await params;
  if (!isUuid(id) || !canRead(me)) notFound();
  const [t, format, article] = await Promise.all([
    getTranslations("news"),
    getFormatter(),
    apiGet<components["schemas"]["NewsArticle"]>(`/news/${id}`),
  ]);
  return (
    <article className="max-w-prose space-y-4 break-words">
      <TextLink href="/news">{t("back")}</TextLink>
      <PageTitle>{article.title}</PageTitle>
      <p className="text-slate-600">
        {format.dateTime(new Date(article.publishedAt), { dateStyle: "long" })} · {article.scopeName}
      </p>
      <p className="whitespace-pre-line">{article.body}</p>
    </article>
  );
}
