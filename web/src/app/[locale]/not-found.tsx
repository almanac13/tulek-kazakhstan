import { useTranslations } from "next-intl";
import { PageTitle } from "@/components/page";
import { Link } from "@/i18n/navigation";

export default function NotFound() {
  const t = useTranslations("notFound");
  return (
    <>
      <PageTitle>{t("heading")}</PageTitle>
      <Link href="/" className="mt-6 inline-block py-2 text-brand underline">
        {t("home")}
      </Link>
    </>
  );
}
