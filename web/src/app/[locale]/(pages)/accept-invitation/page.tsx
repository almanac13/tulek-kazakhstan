"use client";

import { useTranslations } from "next-intl";
import { useState } from "react";
import { CONSENT_VERSION, ConsentFields } from "@/components/consent-fields";
import { Button, Field, FormError, text, useSubmit } from "@/components/form";
import { ButtonLink, Done, PageTitle } from "@/components/page";
import { post, type Schemas } from "@/lib/api-client";
import { linkToken } from "@/lib/link-token";

export default function AcceptInvitationPage() {
  const t = useTranslations();
  const [done, setDone] = useState(false);
  const { pending, error, onSubmit } = useSubmit();

  if (done) {
    return (
      <Done heading={t("invitation.doneHeading")}>
        <p>{t("invitation.doneBody")}</p>
        <ButtonLink href="/login">{t("nav.login")}</ButtonLink>
      </Done>
    );
  }
  return (
    <form
      className="max-w-md space-y-5"
      onSubmit={onSubmit(async (data) => {
        const body: Schemas["AcceptInvitationRequest"] = {
          token: linkToken(),
          fullName: text(data, "fullName"),
          password: String(data.get("password")),
          adult: data.has("adult"),
          consent: data.has("consent"),
          consentVersion: CONSENT_VERSION,
        };
        await post("/auth/accept-invitation", body);
        setDone(true);
      })}
    >
      <PageTitle>{t("invitation.heading")}</PageTitle>
      <p>{t("invitation.body")}</p>
      <Field label={t("fields.fullName")} name="fullName" required maxLength={120} autoComplete="name" />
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
      <ConsentFields />
      <FormError code={error} />
      <Button type="submit" pending={pending}>
        {t("invitation.submit")}
      </Button>
    </form>
  );
}
