"use client";

import { useTranslations } from "next-intl";
import { useState } from "react";
import { Button, Checkbox, Field, FormError, text, TextAreaField, useSubmit } from "@/components/form";
import { ScopeSelect } from "@/components/scope-select";
import { useRouter } from "@/i18n/navigation";
import { post, send, type Schemas } from "@/lib/api-client";

const MAX_KZT = 1_000_000_000_000;

export function CampaignForm({
  campaign,
  scopes = [],
}: {
  campaign?: Schemas["ManagedCampaign"];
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
        const body: Schemas["UpdateCampaignRequest"] = {
          title: text(data, "title"),
          description: text(data, "description"),
          goalKzt: Number(text(data, "goalKzt")),
          raisedKzt: Number(text(data, "raisedKzt")),
          reportedAt: text(data, "reportedAt") || null,
          completed: data.has("completed"),
        };
        if (campaign) {
          await send("PATCH", `/admin/campaigns/${campaign.id}`, body);
          setSaved(true);
        } else {
          const create: Schemas["CreateCampaignRequest"] = { ...body, scopeId: text(data, "scopeId") };
          await post("/admin/campaigns", create);
          router.push("/admin/fund");
        }
        router.refresh();
      })}
    >
      {!campaign && <ScopeSelect scopes={scopes} />}
      <Field
        label={t("fields.title")}
        name="title"
        required
        maxLength={200}
        defaultValue={campaign?.title}
      />
      <TextAreaField
        label={t("fields.description")}
        name="description"
        required
        rows={8}
        maxLength={5000}
        defaultValue={campaign?.description}
      />
      <Field
        label={t("manageFund.goal")}
        name="goalKzt"
        type="number"
        required
        min={1}
        max={MAX_KZT}
        defaultValue={campaign?.goalKzt}
      />
      <Field
        label={t("manageFund.raised")}
        hint={t("manageFund.raisedHint")}
        name="raisedKzt"
        type="number"
        required
        min={0}
        max={MAX_KZT}
        defaultValue={campaign?.raisedKzt ?? 0}
      />
      <Field
        label={t("manageFund.reportedAt")}
        hint={t("manageFund.reportedAtHint")}
        name="reportedAt"
        type="date"
        defaultValue={campaign?.reportedAt ?? ""}
      />
      <Checkbox label={t("manageFund.completed")} name="completed" defaultChecked={campaign?.completed} />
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
