import { getFormatter, getTranslations } from "next-intl/server";
import { notFound } from "next/navigation";
import { ConfirmButton } from "@/components/confirm-button";
import { PageTitle } from "@/components/page";
import { apiGet, requireMe } from "@/lib/api-server";
import type { components } from "@/lib/api-types";
import { AssignRole } from "./assign-role";

type Schemas = components["schemas"];

export default async function RolesPage() {
  const me = await requireMe();
  const organizations = me.roles.filter((grant) => grant.role === "SUPER_ADMIN");
  if (organizations.length === 0) notFound();
  const [t, format, overview, schools] = await Promise.all([
    getTranslations("roles"),
    getFormatter(),
    apiGet<Schemas["RoleOverview"]>("/admin/roles"),
    apiGet<Schemas["ManagedSchool"][]>("/admin/schools"),
  ]);
  const scopeNames = new Map(
    overview.assignments.map((assignment) => [assignment.scopeId, assignment.scopeName]),
  );

  return (
    <div className="space-y-10">
      <div className="space-y-6">
        <PageTitle>{t("heading")}</PageTitle>
        <p className="max-w-prose text-slate-700">{t("intro")}</p>
        <AssignRole
          scopes={{
            AMBASSADOR: schools.flatMap((school) =>
              school.generations.map((generation) => ({
                id: generation.id,
                name: `${school.name}, ${generation.graduationYear}`,
              })),
            ),
            SCHOOL_ADMIN: schools.map(({ id, name }) => ({ id, name })),
            SUPER_ADMIN: organizations.map(({ scopeId }) => ({
              id: scopeId,
              name: scopeNames.get(scopeId) ?? "",
            })),
          }}
        />
      </div>
      <section className="space-y-3">
        <h2 className="text-xl font-bold">{t("current")}</h2>
        <ul className="divide-y divide-slate-300 border-y border-slate-300">
          {overview.assignments.map((assignment) => (
            <li
              key={`${assignment.userId}${assignment.role}${assignment.scopeId}`}
              className="space-y-2 py-4 break-words"
            >
              <h3 className="text-lg font-bold">{assignment.fullName}</h3>
              <p>
                {t(`name.${assignment.role}`)}, {assignment.scopeName}
              </p>
              <p className="text-slate-600">{assignment.email}</p>
              {assignment.userId === me.id ? (
                <p>{t("you")}</p>
              ) : (
                <ConfirmButton
                  label={t("revoke")}
                  confirmLabel={t("revokeConfirm")}
                  subject={assignment.fullName}
                  path={`/admin/roles?${new URLSearchParams({
                    userId: assignment.userId,
                    role: assignment.role,
                    scopeId: assignment.scopeId,
                  })}`}
                />
              )}
            </li>
          ))}
        </ul>
      </section>
      {overview.invitations.length > 0 && (
        <section className="space-y-3">
          <h2 className="text-xl font-bold">{t("invitations")}</h2>
          <ul className="divide-y divide-slate-300 border-y border-slate-300">
            {overview.invitations.map((invitation) => (
              <li key={invitation.id} className="space-y-2 py-4 break-words">
                <h3 className="text-lg font-bold">{invitation.email}</h3>
                <p>
                  {t(`name.${invitation.role}`)}, {invitation.scopeName}
                </p>
                <p className="text-slate-600">
                  {t("expires", {
                    date: format.dateTime(new Date(invitation.expiresAt), { dateStyle: "long" }),
                  })}
                </p>
                <ConfirmButton
                  label={t("cancelInvitation")}
                  confirmLabel={t("cancelInvitationConfirm")}
                  subject={invitation.email}
                  path={`/admin/role-invitations/${invitation.id}`}
                />
              </li>
            ))}
          </ul>
        </section>
      )}
    </div>
  );
}
