import { getTranslations } from "next-intl/server";
import { notFound } from "next/navigation";
import { CampaignFacts, NotPayment } from "@/components/campaign-facts";
import { PageTitle, TextLink } from "@/components/page";
import { apiGet, canSeeFund, isApproved, requireMe } from "@/lib/api-server";
import type { components } from "@/lib/api-types";
import { isUuid } from "@/lib/uuid";
import { InterestForm } from "./interest-form";

export default async function CampaignPage({ params }: { params: Promise<{ id: string }> }) {
  const me = await requireMe();
  const { id } = await params;
  if (!isUuid(id) || !canSeeFund(me)) notFound();
  const [t, campaign] = await Promise.all([
    getTranslations("fund"),
    apiGet<components["schemas"]["CampaignView"]>(`/campaigns/${id}`),
  ]);
  return (
    <article className="max-w-prose space-y-5 break-words">
      <TextLink href="/fund">{t("back")}</TextLink>
      <PageTitle>{campaign.title}</PageTitle>
      <div className="space-y-2">
        <CampaignFacts campaign={campaign} />
      </div>
      <p className="whitespace-pre-line">{campaign.description}</p>
      <NotPayment />
      {isApproved(me) && (campaign.interested || !campaign.completed) && (
        <InterestForm campaign={campaign} />
      )}
    </article>
  );
}
