import { getFormatter, getLocale, getTranslations } from "next-intl/server";
import { notFound } from "next/navigation";
import { Empty } from "@/components/empty";
import { Button, SelectField } from "@/components/form";
import { PageTitle } from "@/components/page";
import { PAGE_SIZE, Pager, pageNumber } from "@/components/pager";
import { apiGet, isSuperAdmin, requireMe } from "@/lib/api-server";
import type { components } from "@/lib/api-types";
import { JOURNAL_ACTIONS } from "@/lib/enums";

export default async function JournalPage({
  searchParams,
}: {
  searchParams: Promise<{ page?: string | string[]; action?: string | string[] }>;
}) {
  const me = await requireMe();
  if (!isSuperAdmin(me)) notFound();
  const params = await searchParams;
  const action = JOURNAL_ACTIONS.find((option) => option === params.action) ?? "";
  const page = pageNumber(params.page);
  const query = (number: number) => `page=${number}${action && `&action=${action}`}`;
  const [t, format, locale, journal] = await Promise.all([
    getTranslations("journal"),
    getFormatter(),
    getLocale(),
    apiGet<components["schemas"]["PageResponseJournalEntry"]>(
      `/admin/audit?${query(page)}&size=${PAGE_SIZE}`,
    ),
  ]);
  return (
    <div className="space-y-6">
      <PageTitle>{t("heading")}</PageTitle>
      <form
        key={action}
        action={`/${locale}/admin/journal`}
        role="search"
        className="grid items-end gap-4 sm:grid-cols-2"
      >
        <SelectField label={t("filter")} name="action" defaultValue={action}>
          <option value="">{t("all")}</option>
          {JOURNAL_ACTIONS.map((option) => (
            <option key={option} value={option}>
              {t(`action.${option}`)}
            </option>
          ))}
        </SelectField>
        <div>
          <Button type="submit">{t("show")}</Button>
        </div>
      </form>
      {journal.items.length === 0 ? (
        <Empty heading={t("empty")} />
      ) : (
        <ul className="divide-y divide-slate-300 border-y border-slate-300">
          {journal.items.map((entry) => (
            <li key={entry.id} className="space-y-1 py-4 break-words">
              <h2 className="font-bold">{t(`action.${entry.action}`)}</h2>
              <p>
                {t("actor")}: {entry.actorName ?? t("noName")}
              </p>
              {entry.targetName && entry.action !== "NAME_CHANGED" && (
                <p>
                  {t("target")}: {entry.targetName}
                </p>
              )}
              <p className="text-sm text-slate-600">
                <time dateTime={entry.createdAt}>
                  {format.dateTime(new Date(entry.createdAt), {
                    day: "numeric",
                    month: "long",
                    year: "numeric",
                    hour: "2-digit",
                    minute: "2-digit",
                    hourCycle: "h23",
                  })}
                </time>
                {entry.scopeName && ` · ${entry.scopeName}`}
              </p>
            </li>
          ))}
        </ul>
      )}
      <Pager page={page} total={journal.total} href={(next) => `/admin/journal?${query(next)}`} />
    </div>
  );
}
