"use client";

import { useTranslations } from "next-intl";
import { useState } from "react";
import { Button, FormError, useOpener, useSubmit } from "@/components/form";
import { useRouter } from "@/i18n/navigation";
import { post, type Schemas } from "@/lib/api-client";

const LIFETIME_DAYS = 90;

export function RotateCode({ schoolId, schoolName }: { schoolId: string; schoolName: string }) {
  const t = useTranslations("codes");
  const router = useRouter();
  const confirmation = useOpener();
  const [code, setCode] = useState<string | null>(null);
  const { pending, error, run } = useSubmit();

  async function rotate() {
    const created = await post<Schemas["NewCode"]>(`/admin/schools/${schoolId}/access-codes`, {
      lifetimeDays: LIFETIME_DAYS,
    });
    setCode(created.code);
    confirmation.close();
    router.refresh();
  }

  return (
    <div className="space-y-3">
      <div role="status">
        {code && (
          <div className="border-l-4 border-sun pl-4">
            <p>{t("newCode")}</p>
            <p className="text-2xl font-bold">{code}</p>
          </div>
        )}
      </div>
      <FormError code={error} />
      {confirmation.isOpen ? (
        <div className="flex flex-wrap gap-3">
          <Button variant="danger" autoFocus pending={pending} onClick={() => run(rotate)}>
            {t("confirm")}
          </Button>
          <Button variant="plain" onClick={confirmation.close}>
            {t("cancel")}
          </Button>
        </div>
      ) : (
        <Button
          variant="plain"
          autoFocus={confirmation.autoFocus}
          aria-label={`${t("rotate")}: ${schoolName}`}
          onClick={confirmation.open}
        >
          {t("rotate")}
        </Button>
      )}
    </div>
  );
}
