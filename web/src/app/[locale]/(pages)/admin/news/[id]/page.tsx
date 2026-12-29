import { getTranslations } from "next-intl/server";
import { notFound } from "next/navigation";
import { PageTitle, TextLink } from "@/components/page";
import { apiGet, isAdmin, requireMe } from "@/lib/api-server";
import type { components } from "@/lib/api-types";
import { isUuid } from "@/lib/uuid";
import { NewsForm } from "../news-form";

export default async function EditNewsPage({ params }: { params: Promise<{ id: string }> }) {
  const me = await requireMe();
  const { id } = await params;
  if (!isUuid(id) || !isAdmin(me)) notFound();
  const [t, news] = await Promise.all([
    getTranslations("manageNews"),
    apiGet<components["schemas"]["ManagedNews"]>(`/admin/news/${id}`),
  ]);
  return (
    <div className="space-y-6">
      <TextLink href="/admin/news">{t("back")}</TextLink>
      <PageTitle>{t("editHeading")}</PageTitle>
      <p>{news.scopeName}</p>
      <NewsForm news={news} />
      {news.status === "published" && <TextLink href={`/news/${id}`}>{t("open")}</TextLink>}
    </div>
  );
}
