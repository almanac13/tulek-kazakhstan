"use client";

import { useTranslations } from "next-intl";

export default function ErrorPage({ reset }: { error: Error; reset: () => void }) {
  const t = useTranslations("error");
  return (
    <div role="alert">
      <h1 className="text-3xl font-bold">{t("heading")}</h1>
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
