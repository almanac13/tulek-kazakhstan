import { getTranslations } from "next-intl/server";
import { notFound } from "next/navigation";
import { ConfirmButton } from "@/components/confirm-button";
import { EventFacts } from "@/components/event-facts";
import { PageTitle, TextLink } from "@/components/page";
import { apiGet, requireMe } from "@/lib/api-server";
import type { components } from "@/lib/api-types";
import { isUuid } from "@/lib/uuid";
import { EventForm } from "../event-form";

export default async function EditEventPage({ params }: { params: Promise<{ id: string }> }) {
  const me = await requireMe();
  const { id } = await params;
  if (!isUuid(id) || me.roles.length === 0) notFound();
  const [t, event] = await Promise.all([
    getTranslations("manageEvents"),
    apiGet<components["schemas"]["ManagedEvent"]>(`/admin/events/${id}`),
  ]);
  const closed = event.cancelled || event.started;
  return (
    <div className="space-y-6">
      <TextLink href="/admin/events">{t("back")}</TextLink>
      <PageTitle>{event.title}</PageTitle>
      <div className="space-y-1 border-l-4 border-sun pl-4 break-words">
        <EventFacts event={event} />
      </div>
      {closed ? (
        <p>{t("closed")}</p>
      ) : (
        <>
          <EventForm event={event} />
          <section className="max-w-prose space-y-3">
            <h2 className="text-xl font-bold">{t("cancelHeading")}</h2>
            <p>{t("cancelBody")}</p>
            <ConfirmButton
              method="POST"
              path={`/admin/events/${id}/cancel`}
              label={t("cancel")}
              confirmLabel={t("cancelConfirm")}
              subject={event.title}
            />
          </section>
        </>
      )}
    </div>
  );
}
