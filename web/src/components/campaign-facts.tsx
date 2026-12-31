import { useFormatter, useTranslations } from "next-intl";

type Facts = {
  scopeName: string;
  goalKzt: number;
  raisedKzt: number;
  reportedAt: string | null;
  completed: boolean;
  interestedCount: number;
};

/** Цель, собранная сумма и день отчёта. Сумму вносит админ, платежей на платформе нет. */
export function CampaignFacts({ campaign }: { campaign: Facts }) {
  const t = useTranslations("fund");
  const format = useFormatter();
  const { goalKzt, raisedKzt, reportedAt } = campaign;
  const share = Math.min(100, (raisedKzt / goalKzt) * 100);
  return (
    <>
      <p className="text-slate-600">{campaign.scopeName}</p>
      {campaign.completed && <p className="font-bold">{t("completed")}</p>}
      <p className="font-medium">
        {t("raised", { raised: format.number(raisedKzt), goal: format.number(goalKzt) })}
      </p>
      {/* SVG, а не style: встроенные стили запрещает Content-Security-Policy. */}
      <svg aria-hidden className="h-2 w-full max-w-md rounded-full bg-slate-200">
        <rect width={`${share}%`} height="100%" className="fill-brand" />
      </svg>
      <p className="text-slate-600">
        {reportedAt
          ? t("reportedAt", { date: format.dateTime(new Date(reportedAt), { dateStyle: "long" }) })
          : t("notReported")}
      </p>
      <p>{t("interested", { count: campaign.interestedCount })}</p>
    </>
  );
}

/** Есть на каждой странице фонда. */
export function NotPayment() {
  const t = useTranslations("fund");
  return <p className="max-w-prose border-l-4 border-sun pl-4 font-medium">{t("notPayment")}</p>;
}
