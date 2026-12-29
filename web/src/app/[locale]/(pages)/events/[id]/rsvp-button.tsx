"use client";

import { useTranslations } from "next-intl";
import { Button, FormError, useSubmit } from "@/components/form";
import { useRouter } from "@/i18n/navigation";
import { send, type Schemas } from "@/lib/api-client";

export function RsvpButton({ eventId, going, full }: { eventId: string; going: boolean; full: boolean }) {
  const t = useTranslations("events");
  const router = useRouter();
  const { pending, error, run } = useSubmit();

  async function rsvp() {
    const body: Schemas["RsvpRequest"] = { going: !going };
    try {
      await send("PUT", `/events/${eventId}/rsvp`, body);
    } finally {
      // И после отказа: последнее место мог занять кто-то другой.
      router.refresh();
    }
  }

  return (
    <div className="space-y-3">
      <p role="status" className="font-bold text-brand">
        {going && t("youGo")}
        {!going && full && t("full")}
      </p>
      <FormError code={error} />
      {(going || !full) && (
        <Button variant={going ? "plain" : "primary"} pending={pending} onClick={() => run(rsvp)}>
          {going ? t("leave") : t("go")}
        </Button>
      )}
    </div>
  );
}
