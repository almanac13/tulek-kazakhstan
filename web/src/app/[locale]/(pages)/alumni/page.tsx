import { getLocale, getTranslations } from "next-intl/server";
import { Button, Field, SelectField } from "@/components/form";
import { PageTitle, TextLink } from "@/components/page";
import { PAGE_SIZE, Pager, pageNumber } from "@/components/pager";
import { Photo, photoUrl } from "@/components/photo";
import { Link } from "@/i18n/navigation";
import { apiGet, canSeeAlumni, isAdmin, requireMe, type Me } from "@/lib/api-server";
import type { components } from "@/lib/api-types";
import { INDUSTRIES } from "@/lib/industries";

type Schemas = components["schemas"];
type School = { id: string; name: string };

async function visibleSchools(me: Me): Promise<School[]> {
  const own = me.memberships
    .filter((membership) => membership.status === "approved")
    .map((membership) => ({ id: membership.schoolId, name: membership.schoolName }));
  const managed = isAdmin(me) ? await apiGet<Schemas["ManagedSchool"][]>("/admin/schools") : [];
  return [...own, ...managed.filter((school) => own.every((other) => other.id !== school.id))];
}

export default async function AlumniPage({
  searchParams,
}: {
  searchParams: Promise<Record<string, string | string[] | undefined>>;
}) {
  const [me, t, locale, params] = await Promise.all([
    requireMe(),
    getTranslations(),
    getLocale(),
    searchParams,
  ]);
  const schools = canSeeAlumni(me) ? await visibleSchools(me) : [];
  const school = schools.find((candidate) => candidate.id === params.school) ?? schools[0];
  if (!school) {
    return (
      <div className="space-y-3">
        <PageTitle>{t("alumni.heading")}</PageTitle>
        <p className="max-w-prose">{t("alumni.closed")}</p>
        {me.memberships.length > 0 && <TextLink href="/application">{t("nav.myApplication")}</TextLink>}
      </div>
    );
  }

  const value = (name: string, limit: number) => String(params[name] ?? "").trim().slice(0, limit);
  const year = value("year", 4);
  const filters = {
    q: value("q", 100),
    year: /^\d{4}$/.test(year) ? year : "",
    city: value("city", 80),
    industry: INDUSTRIES.find((industry) => industry === params.industry) ?? "",
    skill: value("skill", 40),
  };
  const active = Object.entries(filters).filter(([, filter]) => filter);
  const page = pageNumber(params.page);
  const query = (extra: Record<string, string>) =>
    new URLSearchParams([...active, ...Object.entries(extra)]).toString();
  const found = await apiGet<Schemas["PageResponseAlumnusSummary"]>(
    `/schools/${school.id}/alumni?${query({ page: String(page), size: String(PAGE_SIZE) })}`,
  );

  return (
    <div className="space-y-6">
      <PageTitle>{t("alumni.heading")}</PageTitle>
      <p className="text-lg">{school.name}</p>
      <form
        key={query({ school: school.id })}
        action={`/${locale}/alumni`}
        role="search"
        className="grid items-end gap-4 sm:grid-cols-2 lg:grid-cols-3"
      >
        {schools.length > 1 && (
          <SelectField label={t("fields.school")} name="school" defaultValue={school.id}>
            {schools.map((option) => (
              <option key={option.id} value={option.id}>
                {option.name}
              </option>
            ))}
          </SelectField>
        )}
        <Field label={t("alumni.search")} name="q" type="search" maxLength={100} defaultValue={filters.q} />
        <Field
          label={t("fields.graduationYear")}
          name="year"
          inputMode="numeric"
          pattern="[0-9]{4}"
          maxLength={4}
          defaultValue={filters.year}
        />
        <Field label={t("fields.city")} name="city" maxLength={80} defaultValue={filters.city} />
        <SelectField label={t("fields.industry")} name="industry" defaultValue={filters.industry}>
          <option value="">{t("alumni.any")}</option>
          {INDUSTRIES.map((industry) => (
            <option key={industry} value={industry}>
              {t(`industry.${industry}`)}
            </option>
          ))}
        </SelectField>
        <Field label={t("fields.skill")} name="skill" maxLength={40} defaultValue={filters.skill} />
        <div className="flex flex-wrap items-center gap-4">
          <Button type="submit">{t("alumni.submit")}</Button>
          {active.length > 0 && (
            <TextLink href={`/alumni?school=${school.id}`}>{t("alumni.reset")}</TextLink>
          )}
        </div>
      </form>
      <p role="status">{t("alumni.total", { count: found.total })}</p>
      {found.items.length === 0 ? (
        <div>
          <p className="text-xl font-bold">{t("alumni.empty")}</p>
          <p className="mt-1 text-slate-700">{t("alumni.emptyBody")}</p>
        </div>
      ) : (
        <ul className="divide-y divide-slate-300 border-y border-slate-300">
          {found.items.map((person) => (
            <li key={person.userId} className="flex gap-4 py-4">
              <Photo src={photoUrl(person.userId, person.photoId)} name={person.fullName} />
              <div className="min-w-0 break-words">
                <h2 className="text-lg font-bold">
                  <Link href={`/alumni/${person.userId}`} className="text-brand underline">
                    {person.fullName}
                  </Link>
                </h2>
                <p>
                  {[
                    t("alumni.year", { year: String(person.graduationYear) }),
                    person.city,
                    person.industry && t(`industry.${person.industry}`),
                  ]
                    .filter(Boolean)
                    .join(" · ")}
                </p>
                {person.job && <p>{person.job}</p>}
                {person.skills.length > 0 && (
                  <p className="text-sm text-slate-600">{person.skills.join(", ")}</p>
                )}
              </div>
            </li>
          ))}
        </ul>
      )}
      <Pager
        page={page}
        total={found.total}
        href={(next) => `/alumni?${query({ school: school.id, page: String(next) })}`}
      />
    </div>
  );
}
