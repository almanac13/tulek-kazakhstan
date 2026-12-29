import { getTranslations } from "next-intl/server";
import { notFound } from "next/navigation";
import { PageTitle, TextLink } from "@/components/page";
import { apiGet, requireMe } from "@/lib/api-server";
import type { components } from "@/lib/api-types";
import { EventForm } from "../event-form";

export default async function NewEventPage() {
  const me = await requireMe();
  if (me.roles.length === 0) notFound();
  const [t, scopes] = await Promise.all([
    getTranslations("manageEvents"),
    apiGet<components["schemas"]["ManagedScope"][]>("/admin/scopes"),
  ]);
  return (
    <div className="space-y-6">
      <TextLink href="/admin/events">{t("back")}</TextLink>
      <PageTitle>{t("newHeading")}</PageTitle>
      <EventForm scopes={scopes} />
    </div>
  );
}
