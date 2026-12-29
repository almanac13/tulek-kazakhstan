import { getFormatter, getTranslations } from "next-intl/server";
import { notFound } from "next/navigation";
import { ConfirmButton } from "@/components/confirm-button";
import { Empty } from "@/components/empty";
import { PageTitle, TextLink } from "@/components/page";
import { PAGE_SIZE, Pager, pageNumber } from "@/components/pager";
import { Link } from "@/i18n/navigation";
import { apiGet, isAdmin, requireMe } from "@/lib/api-server";
import type { components } from "@/lib/api-types";
import { ResolveReport } from "./resolve-report";

export default async function ReportsPage({
  searchParams,
}: {
  searchParams: Promise<{ page?: string | string[]; resolved?: string | string[] }>;
}) {
  const me = await requireMe();
  if (!isAdmin(me)) notFound();
  const params = await searchParams;
  const open = params.resolved === undefined;
  const page = pageNumber(params.page);
  const [t, format, reports] = await Promise.all([
    getTranslations(),
    getFormatter(),
    apiGet<components["schemas"]["PageResponseReportView"]>(
      `/admin/reports?open=${open}&page=${page}&size=${PAGE_SIZE}`,
    ),
  ]);
  return (
    <div className="space-y-6">
      <PageTitle>{t(open ? "reports.heading" : "reports.resolvedHeading")}</PageTitle>
      <TextLink href={open ? "/admin/reports?resolved=1" : "/admin/reports"}>
        {t(open ? "reports.toResolved" : "reports.toOpen")}
      </TextLink>
      {reports.items.length === 0 ? (
        <Empty heading={t("reports.empty")} />
      ) : (
        <ul className="divide-y divide-slate-300 border-y border-slate-300">
          {reports.items.map((report) => {
            const onAchievement = report.targetType === "achievement";
            const subject = report.achievementTitle ?? report.targetName;
            return (
              <li key={report.id} className="space-y-2 py-5 break-words">
                <h2 className="text-lg font-bold">{t(`report.reason.${report.reason}`)}</h2>
                <p>
                  {t(onAchievement ? "reports.onAchievement" : "reports.onProfile")}
                  {": "}
                  {report.targetBlocked ? (
                    report.targetName
                  ) : (
                    <Link href={`/alumni/${report.targetUserId}`} className="text-brand underline">
                      {report.targetName}
                    </Link>
                  )}
                </p>
                {onAchievement && (
                  <p className="font-medium">{report.achievementTitle ?? t("reports.achievementDeleted")}</p>
                )}
                {report.comment && <p className="max-w-prose whitespace-pre-line">{report.comment}</p>}
                <p className="text-sm text-slate-600">
                  {format.dateTime(new Date(report.createdAt), { dateStyle: "long" })}
                </p>
                {report.achievementHidden && <p>{t("achievements.hidden")}</p>}
                {report.targetBlocked && <p>{t("blocked.isBlocked")}</p>}
                {report.status === "open" ? (
                  <div className="space-y-3 pt-1">
                    <div className="flex flex-wrap items-start gap-3">
                      {report.achievementHidden === false && (
                        <ConfirmButton
                          method="POST"
                          label={t("achievements.hide")}
                          confirmLabel={t("achievements.hideConfirm")}
                          subject={subject}
                          path={`/admin/achievements/${report.targetId}/hide`}
                        />
                      )}
                      {!report.targetBlocked && (
                        <ConfirmButton
                          method="POST"
                          label={t("blocked.block")}
                          confirmLabel={t("blocked.blockConfirm")}
                          subject={report.targetName}
                          path={`/admin/users/${report.targetUserId}/block`}
                        />
                      )}
                    </div>
                    <ResolveReport id={report.id} subject={subject} />
                  </div>
                ) : (
                  <p className="font-bold">
                    {t(report.status === "accepted" ? "reports.accepted" : "reports.dismissed")}
                  </p>
                )}
              </li>
            );
          })}
        </ul>
      )}
      <Pager
        page={page}
        total={reports.total}
        href={(next) => `/admin/reports?page=${next}${open ? "" : "&resolved=1"}`}
      />
    </div>
  );
}
