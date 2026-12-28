"use client";

import { useTranslations } from "next-intl";
import { useState } from "react";
import {
  Button,
  Checkbox,
  Field,
  FormError,
  SelectField,
  text,
  TextAreaField,
  useSubmit,
} from "@/components/form";
import { useRouter } from "@/i18n/navigation";
import { send, type Schemas } from "@/lib/api-client";
import { INDUSTRIES } from "@/lib/industries";

export function ProfileForm({ profile, email }: { profile: Schemas["MyProfile"]; email: string }) {
  const t = useTranslations();
  const router = useRouter();
  const [saved, setSaved] = useState(false);
  const { pending, error, onSubmit } = useSubmit();

  return (
    <form
      className="max-w-md space-y-5"
      onChange={() => setSaved(false)}
      onSubmit={onSubmit(async (data) => {
        setSaved(false);
        const body: Schemas["UpdateProfileRequest"] = {
          fullName: text(data, "fullName"),
          city: text(data, "city") || null,
          job: text(data, "job") || null,
          industry: INDUSTRIES.find((industry) => industry === data.get("industry")) ?? null,
          about: text(data, "about") || null,
          skills: text(data, "skills")
            .split(",")
            .map((skill) => skill.trim())
            .filter(Boolean),
          phone: text(data, "phone") || null,
          showPhone: data.has("showPhone"),
          showEmail: data.has("showEmail"),
          showCity: data.has("showCity"),
        };
        await send("PATCH", "/me/profile", body);
        setSaved(true);
        router.refresh();
      })}
    >
      <h2 className="text-xl font-bold">{t("profile.about")}</h2>
      <Field
        label={t("fields.fullName")}
        name="fullName"
        required
        maxLength={120}
        autoComplete="name"
        defaultValue={profile.fullName}
      />
      <SelectField label={t("fields.industry")} name="industry" defaultValue={profile.industry ?? ""}>
        <option value="">{t("profile.notSet")}</option>
        {INDUSTRIES.map((industry) => (
          <option key={industry} value={industry}>
            {t(`industry.${industry}`)}
          </option>
        ))}
      </SelectField>
      <Field label={t("fields.job")} name="job" maxLength={120} defaultValue={profile.job ?? ""} />
      <Field
        label={t("fields.skills")}
        hint={t("profile.skillsHint")}
        name="skills"
        maxLength={800}
        defaultValue={profile.skills.join(", ")}
      />
      <TextAreaField
        label={t("fields.about")}
        name="about"
        maxLength={1000}
        defaultValue={profile.about ?? ""}
      />
      <Field
        label={t("fields.city")}
        name="city"
        maxLength={80}
        autoComplete="address-level2"
        defaultValue={profile.city ?? ""}
      />
      <Field
        label={t("fields.phone")}
        name="phone"
        type="tel"
        maxLength={26}
        pattern="\s*\+?[0-9 \(\)\-]{5,25}\s*"
        autoComplete="tel"
        defaultValue={profile.phone ?? ""}
      />
      <fieldset className="space-y-1">
        <legend className="text-xl font-bold">{t("profile.privacy")}</legend>
        <p className="text-slate-700">{t("profile.privacyBody")}</p>
        <Checkbox label={t("profile.showPhone")} name="showPhone" defaultChecked={profile.showPhone} />
        <Checkbox label={t("profile.showEmail", { email })} name="showEmail" defaultChecked={profile.showEmail} />
        <Checkbox label={t("profile.showCity")} name="showCity" defaultChecked={profile.showCity} />
      </fieldset>
      <FormError code={error} />
      <div className="flex flex-wrap items-center gap-4">
        <Button type="submit" pending={pending}>
          {t("profile.save")}
        </Button>
        <p role="status" className="font-medium text-brand">
          {saved && t("profile.saved")}
        </p>
      </div>
    </form>
  );
}
