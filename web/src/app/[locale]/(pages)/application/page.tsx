import { getTranslations } from "next-intl/server";
import { ButtonLink, PageTitle } from "@/components/page";
import { requireMe } from "@/lib/api-server";
import { ResubmitForm } from "./resubmit-form";

export default async function ApplicationPage() {
  const [me, t] = await Promise.all([requireMe(), getTranslations("application")]);
  const membership = me.memberships[0];

  if (!membership) {
    return (
      <>
        <PageTitle>{t("none")}</PageTitle>
        <p className="mt-3">{t("noneBody")}</p>
      </>
    );
  }

  const { status, mezunId, rejectionReason } = membership;
  return (
    <div className="space-y-6">
      <PageTitle>{t("heading")}</PageTitle>
      <p>{t("details", { school: membership.schoolName, year: String(membership.graduationYear) })}</p>
      {status === "pending" && (
        <div className="border-l-4 border-sun pl-4">
          <p className="text-xl font-bold">{t("pending")}</p>
          <p className="mt-1 max-w-prose text-slate-700">{t("pendingBody")}</p>
          <p className="mt-3 max-w-prose text-slate-700">{t("pendingNext")}</p>
          <div className="mt-4 flex flex-wrap gap-3">
            <ButtonLink href="/news">{t("toNews")}</ButtonLink>
            <ButtonLink href="/events" plain>
              {t("toEvents")}
            </ButtonLink>
          </div>
        </div>
      )}
      {status === "approved" && (
        <div className="border-l-4 border-brand pl-4">
          <p className="text-xl font-bold text-brand">{t("approved")}</p>
          <p className="mt-3 text-slate-700">{t("approvedBody")}</p>
          <p className="text-2xl font-bold">{mezunId}</p>
          <div className="mt-4 flex flex-wrap gap-3">
            <ButtonLink href="/alumni">{t("toAlumni")}</ButtonLink>
            <ButtonLink href="/profile" plain>
              {t("toProfile")}
            </ButtonLink>
          </div>
        </div>
      )}
      {status === "rejected" && (
        <>
          <div className="border-l-4 border-danger pl-4">
            <p className="text-xl font-bold text-danger">{t("rejected")}</p>
            <p className="mt-1 max-w-prose break-words">
              {t("rejectedReason", { reason: rejectionReason ?? "" })}
            </p>
          </div>
          <ResubmitForm />
        </>
      )}
    </div>
  );
}
