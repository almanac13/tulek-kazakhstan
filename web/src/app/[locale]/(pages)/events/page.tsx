import { getLocale, getTranslations } from "next-intl/server";
import { Closed } from "@/components/closed";
import { EventFacts } from "@/components/event-facts";
import { Button, Checkbox, SelectField } from "@/components/form";
import { PageTitle } from "@/components/page";
import { PAGE_SIZE, Pager, pageNumber } from "@/components/pager";
import { Link } from "@/i18n/navigation";
import { apiGet, canRead, isApproved, requireMe } from "@/lib/api-server";
import type { components } from "@/lib/api-types";

const SCOPES = ["generation", "school", "organization"] as const;
const PERIODS = ["upcoming", "past"] as const;

export default async function EventsPage({
  searchParams,
}: {
  searchParams: Promise<Record<string, string | string[] | undefined>>;
}) {
  const [me, t, locale, params] = await Promise.all([
    requireMe(),
    getTranslations("events"),
    getLocale(),
    searchParams,
  ]);
  if (!canRead(me)) return <Closed heading={t("heading")} />;

  const scope = SCOPES.find((option) => option === params.scope) ?? "";
  const period = PERIODS.find((option) => option === params.period) ?? "upcoming";
  const mine = params.mine !== undefined;
  const page = pageNumber(params.page);
  const query = (number: number) => {
    const search = new URLSearchParams({ period, page: String(number) });
    if (scope) search.set("scope", scope);
    if (mine) search.set("mine", "true");
    return search.toString();
  };
  const events = await apiGet<components["schemas"]["PageResponseEventView"]>(
    `/events?${query(page)}&size=${PAGE_SIZE}`,
  );

  return (
    <div className="space-y-6">
      <PageTitle>{t("heading")}</PageTitle>
      <p className="text-slate-700">{t("timeZone")}</p>
      <form
        key={query(0)}
        action={`/${locale}/events`}
        role="search"
        className="grid items-end gap-4 sm:grid-cols-2 lg:grid-cols-4"
      >
        <SelectField label={t("whose")} name="scope" defaultValue={scope}>
          <option value="">{t("scope.all")}</option>
          {SCOPES.map((option) => (
            <option key={option} value={option}>
              {t(`scope.${option}`)}
            </option>
          ))}
        </SelectField>
        <SelectField label={t("period")} name="period" defaultValue={period}>
          {PERIODS.map((option) => (
            <option key={option} value={option}>
              {t(option)}
            </option>
          ))}
        </SelectField>
        {isApproved(me) && <Checkbox label={t("mine")} name="mine" value="true" defaultChecked={mine} />}
        <div>
          <Button type="submit">{t("show")}</Button>
        </div>
      </form>
      {events.items.length === 0 ? (
        <div>
          <p className="text-xl font-bold">{t("empty")}</p>
          <p className="mt-1 text-slate-700">{t("emptyBody")}</p>
        </div>
      ) : (
        <ul className="divide-y divide-slate-300 border-y border-slate-300">
          {events.items.map((event) => (
            <li key={event.id} className="space-y-1 py-5 break-words">
              <h2 className="text-xl font-bold">
                <Link href={`/events/${event.id}`} className="text-brand underline">
                  {event.title}
                </Link>
              </h2>
              <EventFacts event={event} />
              {event.going && !event.cancelled && (
                <p className="font-bold text-brand">{t(event.started ? "wereGoing" : "youGo")}</p>
              )}
            </li>
          ))}
        </ul>
      )}
      <Pager page={page} total={events.total} href={(next) => `/events?${query(next)}`} />
    </div>
  );
}
