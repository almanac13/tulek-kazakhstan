"use client";

import { useLocale, useTranslations } from "next-intl";
import { useState } from "react";
import { CodeStep, SchoolFields, type CheckedCode } from "@/components/code-step";
import { Button, Checkbox, Field, FormError, text, useSubmit } from "@/components/form";
import { Done, PageTitle, TextLink } from "@/components/page";
import { post, type Schemas } from "@/lib/api-client";

/** Меняется вместе с register.consentText и mezun.consent-version в api. */
const CONSENT_VERSION = "draft-1";

export function RegisterFlow() {
  const t = useTranslations();
  const locale = useLocale();
  const [checked, setChecked] = useState<CheckedCode | null>(null);
  const [sentTo, setSentTo] = useState<string | null>(null);
  const { pending, error, onSubmit } = useSubmit();

  if (sentTo) {
    return (
      <Done heading={t("register.sentHeading")}>
        <p className="break-words">{t("register.sentBody", { email: sentTo })}</p>
      </Done>
    );
  }

  return (
    <div className="space-y-6">
      <PageTitle>{t("register.heading")}</PageTitle>
      {!checked ? (
        <>
          <CodeStep onChecked={setChecked} />
          <TextLink href="/login">{t("register.haveAccount")}</TextLink>
        </>
      ) : (
        <form
          className="max-w-md space-y-5"
          onSubmit={onSubmit(async (data) => {
            const body: Schemas["RegisterRequest"] = {
              code: checked.code,
              email: text(data, "email"),
              password: String(data.get("password")),
              fullName: text(data, "fullName"),
              graduationYear: Number(data.get("graduationYear")),
              className: text(data, "className") || null,
              adult: data.has("adult"),
              consent: data.has("consent"),
              consentVersion: CONSENT_VERSION,
              locale,
            };
            await post("/auth/register", body);
            setSentTo(body.email);
          })}
        >
          <SchoolFields checked={checked} onReset={() => setChecked(null)} />
          <Field label={t("fields.fullName")} name="fullName" required maxLength={120} autoComplete="name" />
          <Field label={t("fields.email")} name="email" type="email" required maxLength={254} autoComplete="email" />
          <Field
            label={t("fields.password")}
            hint={t("fields.passwordHint")}
            name="password"
            type="password"
            required
            minLength={10}
            maxLength={128}
            autoComplete="new-password"
          />
          <Checkbox label={t("register.adult")} name="adult" required />
          <Checkbox label={t("register.consent")} name="consent" required />
          <details>
            <summary className="cursor-pointer py-2 text-brand">{t("register.consentTitle")}</summary>
            <p className="text-slate-700">{t("register.consentText")}</p>
          </details>
          <FormError code={error} />
          <Button type="submit" pending={pending}>
            {t("register.submit")}
          </Button>
        </form>
      )}
    </div>
  );
}
