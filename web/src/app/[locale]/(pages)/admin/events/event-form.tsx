"use client";

import { useTranslations } from "next-intl";
import { useState } from "react";
import { Button, Field, FormError, text, TextAreaField, useSubmit } from "@/components/form";
import { ScopeSelect } from "@/components/scope-select";
import { useRouter } from "@/i18n/navigation";
import { post, send, type Schemas } from "@/lib/api-client";

/** Время уходит как введено, без часового пояса: в UTC его переводит api. */
export function EventForm({
  event,
  scopes = [],
}: {
  event?: Schemas["ManagedEvent"];
  scopes?: Schemas["ManagedScope"][];
}) {
  const t = useTranslations();
  const router = useRouter();
  const [saved, setSaved] = useState(false);
  const { pending, error, onSubmit } = useSubmit();

  return (
    <form
      className="max-w-prose space-y-5"
      onChange={() => setSaved(false)}
      onSubmit={onSubmit(async (data) => {
        const body: Schemas["UpdateEventRequest"] = {
          title: text(data, "title"),
          description: text(data, "description"),
          startsAtLocal: text(data, "startsAtLocal"),
          place: text(data, "place"),
          capacity: Number(text(data, "capacity")) || null,
        };
        if (event) {
          await send("PATCH", `/admin/events/${event.id}`, body);
          setSaved(true);
        } else {
          const create: Schemas["CreateEventRequest"] = { ...body, scopeId: text(data, "scopeId") };
          await post("/admin/events", create);
          router.push("/admin/events");
        }
        router.refresh();
      })}
    >
      {!event && <ScopeSelect scopes={scopes} />}
      <Field label={t("fields.title")} name="title" required maxLength={200} defaultValue={event?.title} />
      <Field
        label={t("fields.startsAt")}
        hint={t("events.timeZone")}
        name="startsAtLocal"
        type="datetime-local"
        required
        defaultValue={event?.startsAtLocal.slice(0, 16)}
      />
      <Field label={t("fields.place")} name="place" required maxLength={200} defaultValue={event?.place} />
      <Field
        label={t("fields.capacity")}
        hint={t("manageEvents.capacityHint")}
        name="capacity"
        type="number"
        min={1}
        max={100_000}
        defaultValue={event?.capacity ?? ""}
      />
      <TextAreaField
        label={t("fields.description")}
        name="description"
        required
        rows={8}
        maxLength={5000}
        defaultValue={event?.description}
      />
      <FormError code={error} />
      <div className="flex flex-wrap items-center gap-4">
        <Button type="submit" pending={pending}>
          {t("common.save")}
        </Button>
        <p role="status" className="font-medium text-brand">
          {saved && t("common.saved")}
        </p>
      </div>
    </form>
  );
}
