import { getTranslations } from "next-intl/server";
import { notFound } from "next/navigation";
import { PageTitle, TextLink } from "@/components/page";
import { apiGet, isAdmin, requireMe } from "@/lib/api-server";
import type { components } from "@/lib/api-types";
import { NewsForm } from "../news-form";

export default async function NewNewsPage() {
  const me = await requireMe();
  if (!isAdmin(me)) notFound();
  const [t, scopes] = await Promise.all([
    getTranslations("manageNews"),
    apiGet<components["schemas"]["ManagedScope"][]>("/admin/scopes"),
  ]);
  return (
    <div className="space-y-6">
      <TextLink href="/admin/news">{t("back")}</TextLink>
      <PageTitle>{t("newHeading")}</PageTitle>
      <NewsForm scopes={scopes.filter((scope) => scope.type !== "generation")} />
    </div>
  );
}
