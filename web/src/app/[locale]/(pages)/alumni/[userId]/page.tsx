import { getTranslations } from "next-intl/server";
import { notFound } from "next/navigation";
import type { ReactNode } from "react";
import { ConfirmButton } from "@/components/confirm-button";
import { PageTitle, TextLink } from "@/components/page";
import { Photo, photoUrl } from "@/components/photo";
import { ReportForm } from "@/components/report-form";
import { apiGet, requireMe } from "@/lib/api-server";
import type { components } from "@/lib/api-types";
import { managedSchools } from "@/lib/schools";
import { isUuid } from "@/lib/uuid";

export default async function AlumnusPage({ params }: { params: Promise<{ userId: string }> }) {
  const me = await requireMe();
  const { userId } = await params;
  if (!isUuid(userId)) notFound();
  const [t, schools, person] = await Promise.all([
    getTranslations(),
    managedSchools(me),
    apiGet<components["schemas"]["AlumnusCard"]>(`/alumni/${userId}`),
  ]);
  const link = "text-brand underline";
  // Скрытых полей в ответе нет, поэтому и строки для них нет.
  const rows: [string, ReactNode][] = [
    [t("fields.school"), person.schoolName],
    [t("fields.graduationYear"), person.graduationYear],
    [t("alumni.className"), person.className],
    [t("fields.city"), person.city],
    [t("fields.industry"), person.industry && t(`industry.${person.industry}`)],
    [t("alumni.job"), person.job],
    [t("fields.skills"), person.skills.join(", ")],
    [
      t("fields.phone"),
      person.phone && (
        <a href={`tel:${person.phone.replace(/[^+\d]/g, "")}`} className={link}>
          {person.phone}
        </a>
      ),
    ],
    [
      t("fields.email"),
      person.email && (
        <a href={`mailto:${person.email}`} className={link}>
          {person.email}
        </a>
      ),
    ],
  ];

  return (
    <article className="space-y-6">
      <TextLink href="/alumni">{t("alumni.back")}</TextLink>
      <div className="flex flex-wrap items-center gap-5">
        <Photo src={photoUrl(person.userId, person.photoId)} name={person.fullName} large />
        <div className="min-w-0 break-words">
          <PageTitle>{person.fullName}</PageTitle>
          <p className="mt-1 text-slate-700">MEZUN ID</p>
          <p className="text-xl font-bold text-brand">{person.mezunId}</p>
        </div>
      </div>
      {person.about && <p className="max-w-prose break-words whitespace-pre-line">{person.about}</p>}
      <dl className="grid max-w-prose gap-x-6 gap-y-3 sm:grid-cols-[auto_1fr]">
        {rows
          .filter(([, value]) => value)
          .map(([label, value]) => (
            <div key={label} className="contents">
              <dt className="text-slate-600">{label}</dt>
              <dd className="min-w-0 font-medium break-words">{value}</dd>
            </div>
          ))}
      </dl>
      {person.userId !== me.id && (
        <div className="flex flex-wrap items-start gap-3 border-t border-slate-300 pt-5">
          {schools.some((school) => school.id === person.schoolId) ? (
            <ConfirmButton
              method="POST"
              label={t("blocked.block")}
              confirmLabel={t("blocked.blockConfirm")}
              subject={person.fullName}
              path={`/admin/users/${person.userId}/block`}
              next="/admin/blocked"
            />
          ) : (
            <ReportForm targetType="user" targetId={person.userId} subject={person.fullName} />
          )}
        </div>
      )}
    </article>
  );
}
