"use client";

import { useTranslations } from "next-intl";
import { Checkbox } from "./form";

/** Меняется вместе с register.consentText и mezun.consent-version в api. */
export const CONSENT_VERSION = "draft-1";

/** Поля adult и consent. */
export function ConsentFields() {
  const t = useTranslations("register");
  return (
    <>
      <Checkbox label={t("adult")} name="adult" required />
      <Checkbox label={t("consent")} name="consent" required />
      <details>
        <summary className="cursor-pointer py-2 text-brand">{t("consentTitle")}</summary>
        <p className="text-slate-700">{t("consentText")}</p>
      </details>
    </>
  );
}
