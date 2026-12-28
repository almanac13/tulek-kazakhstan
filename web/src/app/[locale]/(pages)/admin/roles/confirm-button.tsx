"use client";

import { useTranslations } from "next-intl";
import { useState } from "react";
import { Button, FormError, useSubmit } from "@/components/form";
import { useRouter } from "@/i18n/navigation";
import { send } from "@/lib/api-client";

/** Удаление со вторым нажатием для подтверждения. */
export function ConfirmButton({
  label,
  confirmLabel,
  subject,
  path,
}: {
  label: string;
  confirmLabel: string;
  subject: string;
  path: string;
}) {
  const t = useTranslations("common");
  const router = useRouter();
  const [confirming, setConfirming] = useState(false);
  const { pending, error, run } = useSubmit();

  return (
    <div className="space-y-3">
      <FormError code={error} />
      {confirming ? (
        <div className="flex flex-wrap gap-3">
          <Button
            variant="danger"
            autoFocus
            pending={pending}
            onClick={() =>
              run(async () => {
                await send("DELETE", path);
                router.refresh();
              })
            }
          >
            {confirmLabel}
          </Button>
          <Button variant="plain" onClick={() => setConfirming(false)}>
            {t("cancel")}
          </Button>
        </div>
      ) : (
        <Button variant="plain" aria-label={`${label}: ${subject}`} onClick={() => setConfirming(true)}>
          {label}
        </Button>
      )}
    </div>
  );
}
