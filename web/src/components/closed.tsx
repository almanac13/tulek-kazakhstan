import { getTranslations } from "next-intl/server";
import { PageTitle, TextLink } from "./page";

/** Раздел закрыт после отказа в заявке. */
export async function Closed({ heading }: { heading: string }) {
  const t = await getTranslations();
  return (
    <div className="space-y-3">
      <PageTitle>{heading}</PageTitle>
      <p className="max-w-prose">{t("common.closed")}</p>
      <TextLink href="/application">{t("nav.myApplication")}</TextLink>
    </div>
  );
}
