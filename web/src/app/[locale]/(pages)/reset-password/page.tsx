"use client";

import { useTranslations } from "next-intl";
import { useState } from "react";
import { Button, Field, FormError, useSubmit } from "@/components/form";
import { ButtonLink, Done, PageTitle } from "@/components/page";
import { post } from "@/lib/api-client";
import { linkToken } from "@/lib/link-token";

export default function ResetPasswordPage() {
  const t = useTranslations();
  const [done, setDone] = useState(false);
  const { pending, error, onSubmit } = useSubmit();

  if (done) {
    return (
      <Done heading={t("reset.doneHeading")}>
        <p>{t("reset.doneBody")}</p>
        <ButtonLink href="/login">{t("nav.login")}</ButtonLink>
      </Done>
    );
  }
  return (
    <form
      className="max-w-md space-y-5"
      onSubmit={onSubmit(async (data) => {
        await post("/auth/password/reset", { token: linkToken(), password: String(data.get("password")) });
        setDone(true);
      })}
    >
      <PageTitle>{t("reset.heading")}</PageTitle>
      <Field
        label={t("fields.newPassword")}
        hint={t("fields.passwordHint")}
        name="password"
        type="password"
        required
        minLength={10}
        maxLength={128}
        autoComplete="new-password"
      />
      <FormError code={error} />
      <Button type="submit" pending={pending}>
        {t("reset.submit")}
      </Button>
    </form>
  );
}
