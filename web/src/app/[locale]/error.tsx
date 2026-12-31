"use client";

import { useTranslations } from "next-intl";
import { PageTitle } from "@/components/page";

export default function ErrorPage({ reset }: { error: Error; reset: () => void }) {
  const t = useTranslations("error");
  return (
    <div role="alert">
      <PageTitle>{t("heading")}</PageTitle>
      <p className="mt-3 text-slate-700">{t("body")}</p>
      <button
        type="button"
        onClick={reset}
        className="mt-6 min-h-11 rounded-md bg-brand px-5 font-medium text-white hover:brightness-90"
      >
        {t("retry")}
      </button>
    </div>
  );
}
