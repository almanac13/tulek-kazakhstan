"use client";

import { useTranslations } from "next-intl";
import type { Schemas } from "@/lib/api-client";
import { SelectField } from "./form";

/** Кому видна публикация. После создания не меняется. Единственный вариант выбран сразу. */
export function ScopeSelect({ scopes }: { scopes: Schemas["ManagedScope"][] }) {
  const t = useTranslations("fields");
  const only = scopes.length === 1 ? scopes[0] : undefined;
  return (
    <SelectField label={t("audience")} name="scopeId" required defaultValue={only?.id ?? ""}>
      <option value="" disabled />
      {scopes.map((scope) => (
        <option key={scope.id} value={scope.id}>
          {scope.name}
        </option>
      ))}
    </SelectField>
  );
}
