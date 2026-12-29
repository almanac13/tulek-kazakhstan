import { getTranslations } from "next-intl/server";
import { notFound } from "next/navigation";
import { EventFacts } from "@/components/event-facts";
import { ButtonLink, PageTitle, TextLink } from "@/components/page";
import { PAGE_SIZE, Pager, pageNumber } from "@/components/pager";
import { Link } from "@/i18n/navigation";
import { apiGet, requireMe } from "@/lib/api-server";
import type { components } from "@/lib/api-types";

export default async function ManageEventsPage({
  searchParams,
}: {
  searchParams: Promise<Record<string, string | string[] | undefined>>;
}) {
  const me = await requireMe();
  if (me.roles.length === 0) notFound();
  const params = await searchParams;
  const page = pageNumber(params.page);
  const period = params.period === "past" ? "past" : "upcoming";
  const other = period === "past" ? "upcoming" : "past";
  const [t, events] = await Promise.all([
    getTranslations(),
    apiGet<components["schemas"]["PageResponseManagedEvent"]>(
      `/admin/events?period=${period}&page=${page}&size=${PAGE_SIZE}`,
    ),
  ]);
  return (
    <div className="space-y-6">
      <PageTitle>{t("manageEvents.heading")}</PageTitle>
      <ButtonLink href="/admin/events/new">{t("manageEvents.create")}</ButtonLink>
      <div className="flex flex-wrap items-center gap-x-6">
        <h2 className="text-xl font-bold">{t(`events.${period}`)}</h2>
        <TextLink href={`/admin/events?period=${other}`}>{t(`events.${other}`)}</TextLink>
      </div>
      {events.items.length === 0 ? (
        <p>{t("events.empty")}</p>
      ) : (
        <ul className="divide-y divide-slate-300 border-y border-slate-300">
          {events.items.map((event) => (
            <li key={event.id} className="space-y-1 py-4 break-words">
              <h3 className="text-lg font-bold">
                <Link href={`/admin/events/${event.id}`} className="text-brand underline">
                  {event.title}
                </Link>
              </h3>
              <EventFacts event={event} />
            </li>
          ))}
        </ul>
      )}
      <Pager
        page={page}
        total={events.total}
        href={(next) => `/admin/events?period=${period}&page=${next}`}
      />
    </div>
  );
}
