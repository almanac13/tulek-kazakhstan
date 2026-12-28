"use client";

import { useTranslations } from "next-intl";
import { useState } from "react";
import { CodeStep, SchoolFields, type CheckedCode } from "@/components/code-step";
import { Button, FormError, text, useSubmit } from "@/components/form";
import { useRouter } from "@/i18n/navigation";
import { post, type Schemas } from "@/lib/api-client";

export function ResubmitForm() {
  const t = useTranslations("application");
  const router = useRouter();
  const [checked, setChecked] = useState<CheckedCode | null>(null);
  const { pending, error, onSubmit } = useSubmit();
  return (
    <section className="space-y-4">
      <h2 className="text-2xl font-bold">{t("again")}</h2>
      <p>{t("againIntro")}</p>
      {!checked ? (
        <CodeStep onChecked={setChecked} />
      ) : (
        <form
          className="max-w-md space-y-5"
          onSubmit={onSubmit(async (data) => {
            const body: Schemas["ResubmitRequest"] = {
              code: checked.code,
              graduationYear: Number(data.get("graduationYear")),
              className: text(data, "className") || null,
            };
            await post("/me/application", body);
            router.refresh();
          })}
        >
          <SchoolFields checked={checked} onReset={() => setChecked(null)} />
          <FormError code={error} />
          <Button type="submit" pending={pending}>
            {t("again")}
          </Button>
        </form>
      )}
    </section>
  );
}
