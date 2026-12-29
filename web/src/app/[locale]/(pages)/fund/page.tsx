import { getTranslations } from "next-intl/server";
import { CampaignFacts, NotPayment } from "@/components/campaign-facts";
import { Empty } from "@/components/empty";
import { PageTitle, TextLink } from "@/components/page";
import { PAGE_SIZE, Pager, pageNumber } from "@/components/pager";
import { Link } from "@/i18n/navigation";
import { apiGet, canSeeFund, requireMe } from "@/lib/api-server";
import type { components } from "@/lib/api-types";

export default async function FundPage({
  searchParams,
}: {
  searchParams: Promise<{ page?: string | string[] }>;
}) {
  const [me, t] = await Promise.all([requireMe(), getTranslations()]);
  if (!canSeeFund(me)) {
    return (
      <div className="space-y-3">
        <PageTitle>{t("fund.heading")}</PageTitle>
        <p className="max-w-prose">{t("fund.closed")}</p>
        {me.memberships.length > 0 && <TextLink href="/application">{t("nav.myApplication")}</TextLink>}
      </div>
    );
  }
  const page = pageNumber((await searchParams).page);
  const campaigns = await apiGet<components["schemas"]["PageResponseCampaignView"]>(
    `/campaigns?page=${page}&size=${PAGE_SIZE}`,
  );
  return (
    <div className="space-y-6">
      <PageTitle>{t("fund.heading")}</PageTitle>
      <NotPayment />
      {campaigns.items.length === 0 ? (
        <Empty heading={t("fund.empty")}>{t("fund.emptyBody")}</Empty>
      ) : (
        <ul className="divide-y divide-slate-300 border-y border-slate-300">
          {campaigns.items.map((campaign) => (
            <li key={campaign.id} className="space-y-2 py-5 break-words">
              <h2 className="text-xl font-bold">
                <Link href={`/fund/${campaign.id}`} className="text-brand underline">
                  {campaign.title}
                </Link>
              </h2>
              <CampaignFacts campaign={campaign} />
              {campaign.interested && <p className="font-bold text-brand">{t("fund.youHelp")}</p>}
            </li>
          ))}
        </ul>
      )}
      <Pager page={page} total={campaigns.total} href={(next) => `/fund?page=${next}`} />
    </div>
  );
}
