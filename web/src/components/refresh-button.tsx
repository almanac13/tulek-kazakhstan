"use client";

import { useTranslations } from "next-intl";
import { useTransition } from "react";
import { useRouter } from "@/i18n/navigation";

export function RefreshButton() {
  const t = useTranslations("status");
  const router = useRouter();
  const [pending, startTransition] = useTransition();
  return (
    <button
      type="button"
      aria-disabled={pending}
      onClick={() => {
        if (!pending) startTransition(() => router.refresh());
      }}
      className="mt-6 min-h-11 rounded-md bg-brand px-5 font-medium text-white hover:brightness-90"
    >
      {pending ? t("loading") : t("check")}
    </button>
  );
}
