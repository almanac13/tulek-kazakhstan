"use client";

import { useLocale, useTranslations } from "next-intl";
import { useState } from "react";
import { Button, Field, FormError, text, useSubmit } from "@/components/form";
import { Done, PageTitle } from "@/components/page";
import { post } from "@/lib/api-client";

export default function ForgotPasswordPage() {
  const t = useTranslations();
  const locale = useLocale();
  const [done, setDone] = useState(false);
  const { pending, error, onSubmit } = useSubmit();

  if (done) {
    return (
      <Done heading={t("forgot.doneHeading")}>
        <p>{t("forgot.doneBody")}</p>
      </Done>
    );
  }
  return (
    <form
      className="max-w-md space-y-5"
      onSubmit={onSubmit(async (data) => {
        await post("/auth/password/forgot", { email: text(data, "email"), locale });
        setDone(true);
      })}
    >
      <PageTitle>{t("forgot.heading")}</PageTitle>
      <p>{t("forgot.body")}</p>
      <Field label={t("fields.email")} name="email" type="email" required autoComplete="email" />
      <FormError code={error} />
      <Button type="submit" pending={pending}>
        {t("forgot.submit")}
      </Button>
    </form>
  );
}
