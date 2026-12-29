import { getTranslations } from "next-intl/server";
import { notFound } from "next/navigation";
import { PageTitle, TextLink } from "@/components/page";
import { isApproved, requireMe } from "@/lib/api-server";
import { AchievementForm } from "./achievement-form";

export default async function NewAchievementPage() {
  const me = await requireMe();
  if (!isApproved(me)) notFound();
  const t = await getTranslations("achievements");
  return (
    <div className="space-y-6">
      <TextLink href="/achievements">{t("back")}</TextLink>
      <PageTitle>{t("newHeading")}</PageTitle>
      <p className="max-w-prose text-slate-700">{t("intro")}</p>
      <AchievementForm />
    </div>
  );
}
