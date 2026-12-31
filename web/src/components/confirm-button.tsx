"use client";

import { useTranslations } from "next-intl";
import { Button, FormError, useOpener, useSubmit } from "./form";
import { useRouter } from "@/i18n/navigation";
import { send } from "@/lib/api-client";

/** Необратимое действие со вторым нажатием для подтверждения. */
export function ConfirmButton({
  label,
  confirmLabel,
  subject,
  path,
  method = "DELETE",
  next,
}: {
  label: string;
  confirmLabel: string;
  subject: string;
  path: string;
  method?: "DELETE" | "POST";
  /** Куда перейти, если после действия этой страницы больше нет. */
  next?: string;
}) {
  const t = useTranslations("common");
  const router = useRouter();
  const confirmation = useOpener();
  const { pending, error, run } = useSubmit();

  return (
    <div className="space-y-3">
      <FormError code={error} />
      {confirmation.isOpen ? (
        <div className="flex flex-wrap gap-3">
          <Button
            variant="danger"
            autoFocus
            pending={pending}
            onClick={() =>
              run(async () => {
                await send(method, path);
                confirmation.close();
                if (next) router.push(next);
                router.refresh();
              })
            }
          >
            {confirmLabel}
          </Button>
          <Button variant="plain" onClick={confirmation.close}>
            {t("cancel")}
          </Button>
        </div>
      ) : (
        <Button
          variant="plain"
          autoFocus={confirmation.autoFocus}
          aria-label={`${label}: ${subject}`}
          onClick={confirmation.open}
        >
          {label}
        </Button>
      )}
    </div>
  );
}
