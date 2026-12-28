"use client";

import { useTranslations } from "next-intl";
import { useState } from "react";
import { Button, Field, FormError, useSubmit } from "@/components/form";
import { useRouter } from "@/i18n/navigation";
import { ApiError, send } from "@/lib/api-client";

export function DeleteAccount() {
  const t = useTranslations();
  const router = useRouter();
  const [confirming, setConfirming] = useState(false);
  const { pending, error, onSubmit } = useSubmit();

  async function remove(password: string) {
    try {
      await send("DELETE", "/me", { password });
    } catch (e) {
      // Общий текст про email и пароль здесь сбивал бы с толку.
      if (e instanceof ApiError && e.code === "bad_credentials") throw new ApiError("password_wrong");
      throw e;
    }
    router.replace("/account-deleted");
    router.refresh();
  }

  return (
    <section className="max-w-prose space-y-3">
      <h2 className="text-xl font-bold">{t("profile.deleteHeading")}</h2>
      <p>{t("profile.deleteBody")}</p>
      {confirming ? (
        <form className="max-w-md space-y-4" onSubmit={onSubmit((data) => remove(String(data.get("password"))))}>
          <Field
            label={t("profile.deletePassword")}
            name="password"
            type="password"
            required
            maxLength={128}
            autoComplete="current-password"
            autoFocus
          />
          <FormError code={error} />
          <div className="flex flex-wrap gap-3">
            <Button type="submit" variant="danger" pending={pending}>
              {t("profile.deleteConfirm")}
            </Button>
            <Button variant="plain" onClick={() => setConfirming(false)}>
              {t("common.cancel")}
            </Button>
          </div>
        </form>
      ) : (
        <Button variant="danger" onClick={() => setConfirming(true)}>
          {t("profile.delete")}
        </Button>
      )}
    </section>
  );
}
