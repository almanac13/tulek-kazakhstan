"use client";

import { useTranslations } from "next-intl";
import { post, type Schemas } from "@/lib/api-client";
import { Button, Field, FormError, SelectField, text, useSubmit } from "./form";

export type CheckedCode = Schemas["VerifiedCode"] & { code: string };

/** Первый шаг заявки, новой и повторной. */
export function CodeStep({ onChecked }: { onChecked: (checked: CheckedCode) => void }) {
  const t = useTranslations();
  const { pending, error, onSubmit } = useSubmit();
  return (
    <form
      className="max-w-md space-y-5"
      onSubmit={onSubmit(async (data) => {
        const code = text(data, "code");
        onChecked({ ...(await post<Schemas["VerifiedCode"]>("/access-codes/verify", { code })), code });
      })}
    >
      <p className="text-slate-700">{t("register.codeIntro")}</p>
      <Field label={t("fields.code")} name="code" required maxLength={40} autoComplete="off" autoCapitalize="characters" />
      <FormError code={error} />
      <Button type="submit" pending={pending}>
        {t("register.checkCode")}
      </Button>
    </form>
  );
}

export function SchoolFields({ checked, onReset }: { checked: CheckedCode; onReset: () => void }) {
  const t = useTranslations();
  return (
    <>
      <div className="border-l-4 border-sun pl-4">
        <p className="text-lg font-bold">
          {t("register.school", { school: checked.schoolName, city: checked.city })}
        </p>
        <button type="button" onClick={onReset} className="py-2 text-brand underline">
          {t("register.otherCode")}
        </button>
      </div>
      <SelectField label={t("fields.graduationYear")} name="graduationYear" required defaultValue="">
        <option value="" disabled />
        {checked.graduationYears.map((year) => (
          <option key={year}>{year}</option>
        ))}
      </SelectField>
      <Field label={t("fields.className")} name="className" maxLength={20} autoComplete="off" />
    </>
  );
}
