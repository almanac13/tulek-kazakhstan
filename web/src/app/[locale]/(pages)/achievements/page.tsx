import { getLocale, getTranslations } from "next-intl/server";
import { ConfirmButton } from "@/components/confirm-button";
import { Empty } from "@/components/empty";
import { Button, Checkbox, Field, SelectField } from "@/components/form";
import { ButtonLink, PageTitle, TextLink } from "@/components/page";
import { PAGE_SIZE, Pager, pageNumber } from "@/components/pager";
import { ReportForm } from "@/components/report-form";
import { Link } from "@/i18n/navigation";
import { apiGet, canSeeAlumni, isApproved, requireMe } from "@/lib/api-server";
import type { components } from "@/lib/api-types";
import { ACHIEVEMENT_CATEGORIES } from "@/lib/enums";
import { visibleSchools } from "@/lib/schools";

export default async function AchievementsPage({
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
        <PageTitle>{t("achievements.heading")}</PageTitle>
        <p className="max-w-prose">{t("achievements.closed")}</p>
        {me.memberships.length > 0 && <TextLink href="/application">{t("nav.myApplication")}</TextLink>}
      </div>
    );
  }

  const category = ACHIEVEMENT_CATEGORIES.find((option) => option === params.category) ?? "";
  const year = /^\d{4}$/.test(String(params.year ?? "")) ? String(params.year) : "";
  const mine = params.mine !== undefined;
  const page = pageNumber(params.page);
  const query = (number: number) => {
    const search = new URLSearchParams({ school: school.id, page: String(number) });
    if (category) search.set("category", category);
    if (year) search.set("year", year);
    if (mine) search.set("mine", "true");
    return search.toString();
  };
  const found = await apiGet<components["schemas"]["PageResponseAchievementView"]>(
    `/achievements?${query(page)}&size=${PAGE_SIZE}`,
  );

  return (
    <div className="space-y-6">
      <PageTitle>{t("achievements.heading")}</PageTitle>
      <p className="text-lg">{school.name}</p>
      {isApproved(me) && <ButtonLink href="/achievements/new">{t("achievements.add")}</ButtonLink>}
      <form
        key={query(0)}
        action={`/${locale}/achievements`}
        role="search"
        className="grid items-end gap-4 sm:grid-cols-2 lg:grid-cols-4"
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
        <SelectField label={t("fields.category")} name="category" defaultValue={category}>
          <option value="">{t("achievements.anyCategory")}</option>
          {ACHIEVEMENT_CATEGORIES.map((option) => (
            <option key={option} value={option}>
              {t(`achievements.category.${option}`)}
            </option>
          ))}
        </SelectField>
        <Field
          label={t("fields.year")}
          name="year"
          inputMode="numeric"
          pattern="[0-9]{4}"
          maxLength={4}
          defaultValue={year}
        />
        {isApproved(me) && (
          <Checkbox label={t("achievements.mine")} name="mine" value="true" defaultChecked={mine} />
        )}
        <div>
          <Button type="submit">{t("achievements.show")}</Button>
        </div>
      </form>
      {found.items.length === 0 ? (
        <Empty heading={t("achievements.empty")}>{t("achievements.emptyBody")}</Empty>
      ) : (
        <ul className="divide-y divide-slate-300 border-y border-slate-300">
          {found.items.map((item) => (
            <li key={item.id} className="space-y-2 py-5 break-words">
              <h2 className="text-xl font-bold">{item.title}</h2>
              <p>
                <Link href={`/alumni/${item.userId}`} className="text-brand underline">
                  {item.fullName}
                </Link>
                {` · ${t("alumni.year", { year: String(item.graduationYear) })}`}
              </p>
              <p className="text-slate-600">
                {t(`achievements.category.${item.category}`)}, {item.year}
              </p>
              {item.url && (
                <p>
                  <a
                    href={item.url}
                    target="_blank"
                    rel="noopener noreferrer nofollow"
                    className="text-brand underline"
                  >
                    {t("achievements.link", { host: new URL(item.url).host })}
                  </a>
                </p>
              )}
              {item.hidden && <p className="font-bold text-danger">{t("achievements.hidden")}</p>}
              <div className="flex flex-wrap items-start gap-3 pt-1">
                {item.mine && (
                  <ConfirmButton
                    label={t("achievements.delete")}
                    confirmLabel={t("achievements.deleteConfirm")}
                    subject={item.title}
                    path={`/achievements/${item.id}`}
                  />
                )}
                {school.managed && (
                  <ConfirmButton
                    key={String(item.hidden)}
                    method="POST"
                    label={t(item.hidden ? "achievements.restore" : "achievements.hide")}
                    confirmLabel={t(item.hidden ? "achievements.restoreConfirm" : "achievements.hideConfirm")}
                    subject={item.title}
                    path={`/admin/achievements/${item.id}/${item.hidden ? "restore" : "hide"}`}
                  />
                )}
                {!item.mine && !school.managed && (
                  <ReportForm targetType="achievement" targetId={item.id} subject={item.title} />
                )}
              </div>
            </li>
          ))}
        </ul>
      )}
      <Pager page={page} total={found.total} href={(next) => `/achievements?${query(next)}`} />
    </div>
  );
}
