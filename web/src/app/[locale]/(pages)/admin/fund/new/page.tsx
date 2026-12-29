import { getTranslations } from "next-intl/server";
import { notFound } from "next/navigation";
import { PageTitle, TextLink } from "@/components/page";
import { apiGet, isAdmin, requireMe } from "@/lib/api-server";
import type { components } from "@/lib/api-types";
import { CampaignForm } from "../campaign-form";

export default async function NewCampaignPage() {
  const me = await requireMe();
  if (!isAdmin(me)) notFound();
  const [t, scopes] = await Promise.all([
    getTranslations("manageFund"),
    apiGet<components["schemas"]["ManagedScope"][]>("/admin/scopes"),
  ]);
  return (
    <div className="space-y-6">
      <TextLink href="/admin/fund">{t("back")}</TextLink>
      <PageTitle>{t("newHeading")}</PageTitle>
      <CampaignForm scopes={scopes.filter((scope) => scope.type !== "generation")} />
    </div>
  );
}
