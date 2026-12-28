"use client";

import { useTranslations } from "next-intl";
import { Button, Field, FormError, text, useSubmit } from "@/components/form";
import { PageTitle, TextLink } from "@/components/page";
import { useRouter } from "@/i18n/navigation";
import { post } from "@/lib/api-client";

export default function LoginPage() {
  const t = useTranslations();
  const router = useRouter();
  const { pending, error, onSubmit } = useSubmit();
  return (
    <form
      className="max-w-md space-y-5"
      onSubmit={onSubmit(async (data) => {
        await post("/auth/login", { email: text(data, "email"), password: String(data.get("password")) });
        router.push("/");
        router.refresh();
      })}
    >
      <PageTitle>{t("login.heading")}</PageTitle>
      <Field label={t("fields.email")} name="email" type="email" required autoComplete="username" />
      <Field
        label={t("fields.password")}
        name="password"
        type="password"
        required
        autoComplete="current-password"
      />
      <FormError code={error} />
      <Button type="submit" pending={pending}>
        {t("login.submit")}
      </Button>
      <div className="flex flex-wrap gap-x-6">
        <TextLink href="/forgot-password">{t("login.forgot")}</TextLink>
        <TextLink href="/register">{t("login.apply")}</TextLink>
      </div>
    </form>
  );
}
