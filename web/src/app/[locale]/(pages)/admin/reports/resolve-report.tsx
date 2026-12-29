"use client";

import { useTranslations } from "next-intl";
import { Button, FormError, useSubmit } from "@/components/form";
import { useRouter } from "@/i18n/navigation";
import { post, type Schemas } from "@/lib/api-client";

/** Закрывает жалобу. Скрыть или заблокировать нужно отдельно. */
export function ResolveReport({ id, subject }: { id: string; subject: string }) {
  const t = useTranslations("reports");
  const router = useRouter();
  const { pending, error, run } = useSubmit();
  const resolve = (accepted: boolean) =>
    run(async () => {
      const body: Schemas["ResolveReportRequest"] = { accepted };
      await post(`/admin/reports/${id}/resolve`, body);
      router.refresh();
    });
  return (
    <div className="space-y-3">
      <FormError code={error} />
      <div className="flex flex-wrap gap-3">
        <Button aria-label={`${t("accept")}: ${subject}`} pending={pending} onClick={() => resolve(true)}>
          {t("accept")}
        </Button>
        <Button
          variant="plain"
          aria-label={`${t("dismiss")}: ${subject}`}
          pending={pending}
          onClick={() => resolve(false)}
        >
          {t("dismiss")}
        </Button>
      </div>
    </div>
  );
}
