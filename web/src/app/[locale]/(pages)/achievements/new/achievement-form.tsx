"use client";

import { useTranslations } from "next-intl";
import { Button, Field, FormError, SelectField, text, useSubmit } from "@/components/form";
import { useRouter } from "@/i18n/navigation";
import { post, type Schemas } from "@/lib/api-client";
import { ACHIEVEMENT_CATEGORIES } from "@/lib/enums";

type Request = Schemas["AddAchievementRequest"];

export function AchievementForm() {
  const t = useTranslations();
  const router = useRouter();
  const { pending, error, onSubmit } = useSubmit();
  return (
    <form
      className="max-w-prose space-y-5"
      onSubmit={onSubmit(async (data) => {
        const body: Request = {
          title: text(data, "title"),
          category: text(data, "category") as Request["category"],
          year: Number(text(data, "year")),
          url: text(data, "url") || null,
        };
        await post("/achievements", body);
        router.push("/achievements");
        router.refresh();
      })}
    >
      <Field label={t("achievements.what")} name="title" required maxLength={200} />
      <SelectField label={t("fields.category")} name="category" required defaultValue="">
        <option value="" disabled />
        {ACHIEVEMENT_CATEGORIES.map((category) => (
          <option key={category} value={category}>
            {t(`achievements.category.${category}`)}
          </option>
        ))}
      </SelectField>
      <Field label={t("fields.year")} name="year" type="number" required min={1990} max={2100} />
      <Field
        label={t("fields.url")}
        hint={t("achievements.urlHint")}
        name="url"
        type="url"
        maxLength={500}
      />
      <FormError code={error} />
      <Button type="submit" pending={pending}>
        {t("common.save")}
      </Button>
    </form>
  );
}
