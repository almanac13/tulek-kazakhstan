"use client";

import { useTranslations } from "next-intl";
import { Button, FormError, text, TextAreaField, useSubmit } from "@/components/form";
import { useRouter } from "@/i18n/navigation";
import { send, type Schemas } from "@/lib/api-client";

export function InterestForm({ campaign }: { campaign: Schemas["CampaignView"] }) {
  const t = useTranslations("fund");
  const router = useRouter();
  const { pending, error, run, onSubmit } = useSubmit();

  async function save(body: Schemas["InterestRequest"]) {
    try {
      await send("PUT", `/campaigns/${campaign.id}/interest`, body);
    } finally {
      // И после отказа: проект могли завершить.
      router.refresh();
    }
  }

  if (campaign.interested) {
    return (
      <div className="space-y-3">
        <p role="status" className="font-bold text-brand">
          {t("youHelp")}
        </p>
        {campaign.comment && (
          <p className="whitespace-pre-line">
            {t("yourComment")}: {campaign.comment}
          </p>
        )}
        <FormError code={error} />
        <Button variant="plain" pending={pending} onClick={() => run(() => save({ interested: false, comment: null }))}>
          {t("cancel")}
        </Button>
      </div>
    );
  }
  return (
    <form
      className="space-y-4"
      onSubmit={onSubmit((data) => save({ interested: true, comment: text(data, "comment") || null }))}
    >
      <TextAreaField label={t("comment")} name="comment" rows={3} maxLength={500} />
      <p className="text-slate-700">{t("whoSees")}</p>
      <FormError code={error} />
      <Button type="submit" pending={pending}>
        {t("help")}
      </Button>
    </form>
  );
}
