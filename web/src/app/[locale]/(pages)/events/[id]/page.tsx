import { getTranslations } from "next-intl/server";
import { notFound } from "next/navigation";
import { EventFacts } from "@/components/event-facts";
import { PageTitle, TextLink } from "@/components/page";
import { apiGet, canRead, isApproved, requireMe } from "@/lib/api-server";
import type { components } from "@/lib/api-types";
import { isUuid } from "@/lib/uuid";
import { RsvpButton } from "./rsvp-button";

export default async function EventPage({ params }: { params: Promise<{ id: string }> }) {
  const me = await requireMe();
  const { id } = await params;
  if (!isUuid(id) || !canRead(me)) notFound();
  const [t, event] = await Promise.all([
    getTranslations("events"),
    apiGet<components["schemas"]["EventView"]>(`/events/${id}`),
  ]);
  const full = event.capacity !== null && event.goingCount >= event.capacity;

  function participation() {
    if (event.cancelled) return null;
    if (event.started) return <p className="font-medium">{t("started")}</p>;
    if (!isApproved(me)) {
      return me.memberships.length > 0 ? <p className="font-medium">{t("afterApproval")}</p> : null;
    }
    return <RsvpButton eventId={event.id} going={event.going} full={full} />;
  }

  return (
    <article className="max-w-prose space-y-5 break-words">
      <TextLink href="/events">{t("back")}</TextLink>
      <PageTitle>{event.title}</PageTitle>
      <div className="space-y-1 border-l-4 border-sun pl-4">
        <EventFacts event={event} />
        <p className="text-sm text-slate-600">{t("timeZone")}</p>
      </div>
      {participation()}
      <p className="whitespace-pre-line">{event.description}</p>
    </article>
  );
}
