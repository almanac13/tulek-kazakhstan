"use client";

import { useTranslations } from "next-intl";
import { useState } from "react";
import { Button, FormError, SelectField, text, TextAreaField, useOpener, useSubmit } from "./form";
import { post, type Schemas } from "@/lib/api-client";
import { REPORT_REASONS } from "@/lib/enums";

type Request = Schemas["CreateReportRequest"];

export function ReportForm({
  targetType,
  targetId,
  subject,
}: {
  targetType: Request["targetType"];
  targetId: string;
  subject: string;
}) {
  const t = useTranslations();
  const [sent, setSent] = useState(false);
  const form = useOpener();
  const { pending, error, onSubmit } = useSubmit();

  if (sent) {
    return (
      <p role="status" className="font-medium text-brand">
        {t("report.sent")}
      </p>
    );
  }
  if (!form.isOpen) {
    return (
      <Button
        variant="plain"
        autoFocus={form.autoFocus}
        aria-label={`${t("report.open")}: ${subject}`}
        onClick={form.open}
      >
        {t("report.open")}
      </Button>
    );
  }
  return (
    <form
      aria-label={`${t("report.open")}: ${subject}`}
      className="max-w-prose space-y-4 border-l-4 border-sun pl-4"
      onSubmit={onSubmit(async (data) => {
        const body: Request = {
          targetType,
          targetId,
          reason: text(data, "reason") as Request["reason"],
          comment: text(data, "comment") || null,
        };
        await post("/reports", body);
        setSent(true);
      })}
    >
      <p>{t("report.who")}</p>
      <SelectField label={t("report.reasonLabel")} name="reason" required defaultValue="" autoFocus>
        <option value="" disabled />
        {REPORT_REASONS.map((reason) => (
          <option key={reason} value={reason}>
            {t(`report.reason.${reason}`)}
          </option>
        ))}
      </SelectField>
      <TextAreaField label={t("report.comment")} name="comment" rows={3} maxLength={500} />
      <FormError code={error} />
      <div className="flex flex-wrap gap-3">
        <Button type="submit" pending={pending}>
          {t("report.send")}
        </Button>
        <Button variant="plain" onClick={form.close}>
          {t("common.cancel")}
        </Button>
      </div>
    </form>
  );
}
