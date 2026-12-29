import { getTranslations } from "next-intl/server";
import { notFound } from "next/navigation";
import { CampaignFacts } from "@/components/campaign-facts";
import { Empty } from "@/components/empty";
import { ButtonLink, PageTitle } from "@/components/page";
import { PAGE_SIZE, Pager, pageNumber } from "@/components/pager";
import { Link } from "@/i18n/navigation";
import { apiGet, isAdmin, requireMe } from "@/lib/api-server";
import type { components } from "@/lib/api-types";

export default async function ManageFundPage({
  searchParams,
}: {
  searchParams: Promise<{ page?: string | string[] }>;
}) {
  const me = await requireMe();
  if (!isAdmin(me)) notFound();
  const page = pageNumber((await searchParams).page);
  const [t, campaigns] = await Promise.all([
    getTranslations(),
    apiGet<components["schemas"]["PageResponseManagedCampaign"]>(
      `/admin/campaigns?page=${page}&size=${PAGE_SIZE}`,
    ),
  ]);
  return (
    <div className="space-y-6">
      <PageTitle>{t("manageFund.heading")}</PageTitle>
      <ButtonLink href="/admin/fund/new">{t("manageFund.create")}</ButtonLink>
      {campaigns.items.length === 0 ? (
        <Empty heading={t("fund.empty")} />
      ) : (
        <ul className="divide-y divide-slate-300 border-y border-slate-300">
          {campaigns.items.map((campaign) => (
            <li key={campaign.id} className="space-y-2 py-4 break-words">
              <h2 className="text-lg font-bold">
                <Link href={`/admin/fund/${campaign.id}`} className="text-brand underline">
                  {campaign.title}
                </Link>
              </h2>
              <CampaignFacts campaign={campaign} />
            </li>
          ))}
        </ul>
      )}
      <Pager page={page} total={campaigns.total} href={(next) => `/admin/fund?page=${next}`} />
    </div>
  );
}
