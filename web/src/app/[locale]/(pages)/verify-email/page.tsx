"use client";

import { useTranslations } from "next-intl";
import { useState } from "react";
import { Button, FormError, useSubmit } from "@/components/form";
import { ButtonLink, Done, PageTitle } from "@/components/page";
import { post } from "@/lib/api-client";
import { linkToken } from "@/lib/link-token";

/** Подтверждает только нажатие: почтовые сканеры открывают ссылки сами. */
export default function VerifyEmailPage() {
  const t = useTranslations("verify");
  const [done, setDone] = useState(false);
  const { pending, error, run } = useSubmit();

  if (done) {
    return (
      <Done heading={t("doneHeading")}>
        <p>{t("doneBody")}</p>
        <ButtonLink href="/login">{t("login")}</ButtonLink>
      </Done>
    );
  }
  return (
    <div className="max-w-md space-y-5">
      <PageTitle>{t("heading")}</PageTitle>
      <p>{t("body")}</p>
      <FormError code={error} />
      <Button
        pending={pending}
        onClick={() =>
          run(async () => {
            await post("/auth/verify-email", { token: linkToken() });
            setDone(true);
          })
        }
      >
        {t("submit")}
      </Button>
    </div>
  );
}
