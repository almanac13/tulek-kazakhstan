"use client";

import { useLocale, useTranslations } from "next-intl";
import { useState } from "react";
import { Button, Field, FormError, SelectField, text, useSubmit } from "@/components/form";
import { useRouter } from "@/i18n/navigation";
import { post, type Schemas } from "@/lib/api-client";

type Role = Schemas["AssignRoleRequest"]["role"];
const ROLES = ["AMBASSADOR", "SCHOOL_ADMIN", "SUPER_ADMIN"] as const satisfies readonly Role[];

export function AssignRole({ scopes }: { scopes: Record<Role, { id: string; name: string }[]> }) {
  const t = useTranslations();
  const locale = useLocale();
  const router = useRouter();
  const [role, setRole] = useState<Role>("AMBASSADOR");
  const [note, setNote] = useState("");
  const { pending, error, onSubmit } = useSubmit();

  return (
    <form
      className="max-w-md space-y-5"
      onSubmit={onSubmit(async (data) => {
        setNote("");
        const body: Schemas["AssignRoleRequest"] = {
          email: text(data, "email"),
          role,
          scopeId: text(data, "scopeId"),
          locale,
        };
        const { invited } = await post<Schemas["AssignRoleResult"]>("/admin/roles", body);
        setNote(t(invited ? "roles.invited" : "roles.assigned", { email: body.email }));
        router.refresh();
      })}
    >
      <h2 className="text-xl font-bold">{t("roles.assignHeading")}</h2>
      <SelectField
        label={t("roles.role")}
        name="role"
        value={role}
        onChange={(event) => setRole(ROLES.find((option) => option === event.target.value) ?? role)}
      >
        {ROLES.map((option) => (
          <option key={option} value={option}>
            {t(`roles.name.${option}`)}
          </option>
        ))}
      </SelectField>
      <SelectField key={role} label={t(`roles.scope.${role}`)} name="scopeId" required defaultValue="">
        <option value="" disabled />
        {scopes[role].map((scope) => (
          <option key={scope.id} value={scope.id}>
            {scope.name}
          </option>
        ))}
      </SelectField>
      <Field
        label={t("fields.email")}
        hint={t(role === "AMBASSADOR" ? "roles.ambassadorHint" : "roles.emailHint")}
        name="email"
        type="email"
        required
        maxLength={254}
        autoComplete="off"
      />
      <FormError code={error} />
      <Button type="submit" pending={pending}>
        {t("roles.assign")}
      </Button>
      <p role="status" className={note ? "border-l-4 border-brand pl-4 font-medium break-words" : ""}>
        {note}
      </p>
    </form>
  );
}
