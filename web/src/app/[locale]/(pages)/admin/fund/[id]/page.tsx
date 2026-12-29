import { getFormatter, getTranslations } from "next-intl/server";
import { notFound } from "next/navigation";
import { Empty } from "@/components/empty";
import { PageTitle, TextLink } from "@/components/page";
import { PAGE_SIZE, Pager, pageNumber } from "@/components/pager";
import { Link } from "@/i18n/navigation";
import { apiGet, isAdmin, requireMe } from "@/lib/api-server";
import type { components } from "@/lib/api-types";
import { isUuid } from "@/lib/uuid";
import { CampaignForm } from "../campaign-form";

type Schemas = components["schemas"];

export default async function EditCampaignPage({
  params,
  searchParams,
}: {
  params: Promise<{ id: string }>;
  searchParams: Promise<{ page?: string | string[] }>;
}) {
  const me = await requireMe();
  const { id } = await params;
  if (!isUuid(id) || !isAdmin(me)) notFound();
  const page = pageNumber((await searchParams).page);
  const [t, format, campaign, interests] = await Promise.all([
    getTranslations(),
    getFormatter(),
    apiGet<Schemas["ManagedCampaign"]>(`/admin/campaigns/${id}`),
    apiGet<Schemas["PageResponseInterestView"]>(
      `/admin/campaigns/${id}/interests?page=${page}&size=${PAGE_SIZE}`,
    ),
  ]);
  return (
    <div className="space-y-10">
      <div className="space-y-6">
        <TextLink href="/admin/fund">{t("manageFund.back")}</TextLink>
        <PageTitle>{campaign.title}</PageTitle>
        <p>{campaign.scopeName}</p>
        <CampaignForm campaign={campaign} />
      </div>
      <section className="space-y-3">
        <h2 className="text-xl font-bold">{t("manageFund.interests", { count: interests.total })}</h2>
        <p className="max-w-prose text-slate-700">{t("manageFund.interestsBody")}</p>
        {interests.items.length === 0 ? (
          <Empty heading={t("manageFund.noInterests")} />
        ) : (
          <ul className="divide-y divide-slate-300 border-y border-slate-300">
            {interests.items.map((person) => (
              <li key={person.userId} className="space-y-1 py-4 break-words">
                <h3 className="text-lg font-bold">
                  <Link href={`/alumni/${person.userId}`} className="text-brand underline">
                    {person.fullName}
                  </Link>
                </h3>
                {person.schoolName && (
                  <p>
                    {person.schoolName} · {t("alumni.year", { year: String(person.graduationYear) })}
                  </p>
                )}
                {person.comment && <p className="max-w-prose whitespace-pre-line">{person.comment}</p>}
                <p className="text-sm text-slate-600">
                  {format.dateTime(new Date(person.createdAt), { dateStyle: "long" })}
                </p>
              </li>
            ))}
          </ul>
        )}
        <Pager page={page} total={interests.total} href={(next) => `/admin/fund/${id}?page=${next}`} />
      </section>
    </div>
  );
}
