import { getFormatter, getTranslations } from "next-intl/server";
import { notFound } from "next/navigation";
import { ConfirmButton } from "@/components/confirm-button";
import { Empty } from "@/components/empty";
import { PageTitle } from "@/components/page";
import { PAGE_SIZE, Pager, pageNumber } from "@/components/pager";
import { apiGet, isAdmin, requireMe } from "@/lib/api-server";
import type { components } from "@/lib/api-types";

export default async function BlockedPage({
  searchParams,
}: {
  searchParams: Promise<{ page?: string | string[] }>;
}) {
  const me = await requireMe();
  if (!isAdmin(me)) notFound();
  const page = pageNumber((await searchParams).page);
  const [t, format, blocked] = await Promise.all([
    getTranslations("blocked"),
    getFormatter(),
    apiGet<components["schemas"]["PageResponseBlockedUser"]>(
      `/admin/blocked-users?page=${page}&size=${PAGE_SIZE}`,
    ),
  ]);
  return (
    <div className="space-y-6">
      <PageTitle>{t("heading")}</PageTitle>
      <p className="max-w-prose text-slate-700">{t("intro")}</p>
      {blocked.items.length === 0 ? (
        <Empty heading={t("empty")} />
      ) : (
        <ul className="divide-y divide-slate-300 border-y border-slate-300">
          {blocked.items.map((person) => (
            <li key={person.userId} className="space-y-2 py-4 break-words">
              <h2 className="text-lg font-bold">{person.fullName}</h2>
              {person.generationName && <p>{person.generationName}</p>}
              {person.blockedAt && (
                <p className="text-slate-600">
                  {t("since", { date: format.dateTime(new Date(person.blockedAt), { dateStyle: "long" }) })}
                </p>
              )}
              <ConfirmButton
                method="POST"
                label={t("unblock")}
                confirmLabel={t("unblockConfirm")}
                subject={person.fullName}
                path={`/admin/users/${person.userId}/unblock`}
              />
            </li>
          ))}
        </ul>
      )}
      <Pager page={page} total={blocked.total} href={(next) => `/admin/blocked?page=${next}`} />
    </div>
  );
}
