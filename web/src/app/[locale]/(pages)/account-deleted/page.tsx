import { getTranslations } from "next-intl/server";
import { Done } from "@/components/page";

export default async function AccountDeletedPage() {
  const t = await getTranslations("profile");
  return (
    <Done heading={t("deletedHeading")}>
      <p>{t("deletedBody")}</p>
    </Done>
  );
}
